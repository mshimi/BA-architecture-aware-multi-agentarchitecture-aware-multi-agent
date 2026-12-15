package com.example.demo.catalog.internal.application;

import com.example.demo.catalog.BookingPricing;
import com.example.demo.catalog.internal.application.usecases.commercial.quoting.BookingQuoteUseCase;
import com.example.demo.catalog.internal.application.usecases.commercial.quoting.QuotingException;
import com.example.demo.catalog.internal.domain.commercials.BookingQuotationException;
import com.example.demo.catalog.internal.domain.commercials.BookingQuote;
import com.example.demo.catalog.internal.domain.commercials.BookingRequest;
import com.example.demo.catalog.internal.domain.commercials.pricing.Party;
import com.example.demo.catalog.internal.external.ExcursionRefGateway;
import com.example.demo.catalog.internal.queries.ExcursionQueries;
import com.example.demo.catalog.internal.queries.views.ExcursionRow;
import com.example.demo.shared.domain.Result;
import com.example.demo.shared.domain.time.BusinessTime;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * The catalog-internal implementation of the public {@link BookingPricing} port. It maps the public slug-based
 * {@link Request} onto {@link BookingQuoteUseCase} (quoting by slug), then maps the internal {@code BookingQuote}
 * back to the public {@link Quote} and every failure onto a {@link Failure} — so callers never see the catalog's
 * internal quoting types. Package-private; reached only through the public interface.
 */
@Component
class BookingPricingAdapter implements BookingPricing {

    private final BookingQuoteUseCase bookingQuote;
    private final ExcursionQueries excursionQueries;
    private final ExcursionRefGateway excursionRefs;
    private final com.example.demo.catalog.internal.domain.commercials.ExcursionCommercialsRepository commercials;

    private final java.time.Clock clock;

    BookingPricingAdapter(BookingQuoteUseCase bookingQuote, ExcursionQueries excursionQueries,
            ExcursionRefGateway excursionRefs,
            com.example.demo.catalog.internal.domain.commercials.ExcursionCommercialsRepository commercials,
            java.time.Clock clock) {
        this.bookingQuote = bookingQuote;
        this.excursionQueries = excursionQueries;
        this.excursionRefs = excursionRefs;
        this.commercials = commercials;
        this.clock = clock;
    }

    @Override
    public int remainingSeats(String slug, LocalDate date, String timeSlot) {
        if (slug == null || date == null || timeSlot == null) {
            return 0;
        }
        // Conservative on every unknown: no commercials ⇒ nothing sellable. The read goes through the caching
        // repository, but the seat subtraction inside is live (the SoldSeats window is fetched per call).
        return commercials.findBySlug(slug)
                .map(loaded -> loaded.remainingSeats(date, timeSlot, clock.instant()))
                .orElse(0);
    }

    @Override
    public Result<Quote, Failure> quote(Request request) {
        List<Integer> childAges = request.childrenAges() == null ? List.of() : request.childrenAges();
        BookingRequest bookingRequest = new BookingRequest(
                request.date(),
                BusinessTime.today(clock),
                request.timeSlot(),
                new Party(request.adults(), childAges),
                request.areaId());

        Result<BookingQuote, QuotingException> result;
        try {
            result = bookingQuote.execute(BookingQuoteUseCase.Command.of(request.slug(), bookingRequest));
        } catch (BookingQuotationException notBookable) {
            return Result.failure(Failure.NOT_BOOKABLE);
        }
        return result.fold(quote -> toResult(quote, request.priceOnly()),
                failure -> Result.failure(toFailure(failure)));
    }

    private Result<Quote, Failure> toResult(BookingQuote quote, boolean priceOnly) {
        // A cart item must carry a cancellation policy; an excursion without one cannot be booked.
        if (quote.cancellationPolicy() == null) {
            return Result.failure(Failure.NOT_BOOKABLE);
        }
        return Result.success(toQuote(quote, priceOnly));
    }

    private Quote toQuote(BookingQuote q, boolean priceOnly) {
        // One read of the excursion row for both the booking-field assignments and the amendment rule — skipped
        // entirely for a price-only quote (the row read plus per-field resolution is the most expensive part of
        // this mapping, and the preview never looks at either).
        ExcursionRow excursion = priceOnly ? null : excursionQueries.byId(q.excursionId()).orElse(null);
        var policy = q.cancellationPolicy();
        Quote.Cancellation cancellation = new Quote.Cancellation(policy.id(), policy.name(),
                policy.tiers().stream()
                        .map(tier -> new Quote.Cancellation.Tier(tier.hoursBeforeDeparture(), tier.refundPercent()))
                        .toList());
        return new Quote(
                q.excursionId(),
                q.supplierId(),
                q.currency(),
                q.scheduleId(),
                q.priceRuleId(),
                q.offerId(),
                q.childrenPolicy() == null ? null : q.childrenPolicy().id(),
                cancellation,
                q.adultNet(),
                q.childFares().stream().map(fare -> new Quote.ChildNet(fare.age(), fare.net())).toList(),
                q.net(),
                q.offerSaving(),
                toTransfer(q.transfer()),
                bookingFields(excursion),
                q.zone() == null ? com.example.demo.shared.domain.time.BusinessTime.ZONE_ID : q.zone().getId(),
                amendment(excursion),
                q.confirmationMode().needsSupplierConfirmation());
    }

    /**
     * The rule governing later changes to those answers, quoted so the cart can freeze it with them. An
     * excursion that never chose one — or one that no longer resolves — quotes the platform default.
     */
    private static Quote.BookingFieldAmendment amendment(ExcursionRow excursion) {
        ExcursionRow.BookingFieldAmendment rule = excursion == null ? null : excursion.bookingFieldAmendment();
        if (rule == null) {
            return new Quote.BookingFieldAmendment(Quote.AmendmentPolicy.ALLOWED,
                    com.example.demo.catalog.internal.domain.excursion.classification.BookingFieldAmendment
                            .DEFAULT_HOURS_BEFORE_START);
        }
        return new Quote.BookingFieldAmendment(Quote.AmendmentPolicy.valueOf(rule.policy().name()),
                rule.hoursBeforeStart());
    }

    private Quote.Transfer toTransfer(BookingQuote.Transfer transfer) {
        return transfer == null
                ? null
                : new Quote.Transfer(transfer.areaId(), transfer.available(), transfer.perPerson(), transfer.total(),
                        transfer.pickupEarliestMinutes(), transfer.pickupLatestMinutes());
    }

    /**
     * The excursion's custom booking fields — each assignment ({@code required} / {@code scope} / {@code sortOrder})
     * merged with its resolved field definition ({@code code} / {@code type} / {@code label} / {@code options}).
     * Mirrors {@code StorefrontExcursionMapper.bookingFields}; an unresolved definition keeps the id with null
     * code/type/label. Empty when the excursion has no assignments.
     */
    private List<Quote.BookingField> bookingFields(ExcursionRow excursion) {
        List<ExcursionRow.BookingField> assignments = excursion == null ? List.of() : excursion.bookingFields();
        return assignments.stream()
                .map(assignment -> {
                    var definition = excursionRefs.bookingField(assignment.bookingFieldId());
                    return new Quote.BookingField(
                            assignment.bookingFieldId(),
                            definition.map(ExcursionRefGateway.BookingFieldDetailInfo::code).orElse(null),
                            definition.map(d -> mapType(d.type())).orElse(null),
                            definition.map(ExcursionRefGateway.BookingFieldDetailInfo::label).orElse(null),
                            definition.map(ExcursionRefGateway.BookingFieldDetailInfo::placeholder).orElse(null),
                            definition.map(ExcursionRefGateway.BookingFieldDetailInfo::helpText).orElse(null),
                            definition.map(BookingPricingAdapter::options).orElse(List.of()),
                            assignment.required(),
                            mapScope(assignment.scope()),
                            assignment.sortOrder(),
                            definition.map(d -> mapPrefillSource(d.prefill())).orElse(Quote.PrefillSource.NONE));
                })
                .toList();
    }

    private static List<String> options(ExcursionRefGateway.BookingFieldDetailInfo definition) {
        return definition.selectOptions() == null ? List.of() : definition.selectOptions();
    }

    private static Quote.FieldType mapType(ExcursionRefGateway.FieldType type) {
        return switch (type) {
            case TEXT -> Quote.FieldType.TEXT;
            case EMAIL -> Quote.FieldType.EMAIL;
            case TEL -> Quote.FieldType.TEL;
            case DATE -> Quote.FieldType.DATE;
            case SELECT -> Quote.FieldType.SELECT;
        };
    }

    private static Quote.Scope mapScope(String scope) {
        return "PER_PARTICIPANT".equals(scope) ? Quote.Scope.PER_PARTICIPANT : Quote.Scope.PER_BOOKING;
    }

    private static Quote.PrefillSource mapPrefillSource(ExcursionRefGateway.Prefill source) {
        return source == null ? Quote.PrefillSource.NONE : switch (source) {
            case NONE -> Quote.PrefillSource.NONE;
            case CUSTOMER_FULL_NAME -> Quote.PrefillSource.CUSTOMER_FULL_NAME;
            case CUSTOMER_EMAIL -> Quote.PrefillSource.CUSTOMER_EMAIL;
            case CUSTOMER_PHONE -> Quote.PrefillSource.CUSTOMER_PHONE;
            case CUSTOMER_NATIONALITY -> Quote.PrefillSource.CUSTOMER_NATIONALITY;
            case CUSTOMER_BIRTHDATE -> Quote.PrefillSource.CUSTOMER_BIRTHDATE;
        };
    }

    private Failure toFailure(QuotingException failure) {
        return switch (failure) {
            case QuotingException.ExcursionNotFound ignored -> Failure.EXCURSION_NOT_FOUND;
            case QuotingException.NotPublished ignored -> Failure.NOT_PUBLISHED;
        };
    }
}
