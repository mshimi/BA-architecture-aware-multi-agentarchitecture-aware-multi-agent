package com.example.demo.cart.internal.external;

import com.example.demo.cart.BookingFieldAmendment;
import com.example.demo.cart.BookingFields;
import com.example.demo.cart.CancellationSnapshot;
import com.example.demo.catalog.BookingPricing;
import com.example.demo.catalog.ExcursionCardQueries;
import com.example.demo.shared.domain.Result;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.money.Money;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Anti-corruption gateway over the {@code catalog} module — the single place the booking module prices an excursion
 * and reads its live storefront card. Wraps {@link BookingPricing} (pricing) and {@link ExcursionCardQueries} (card),
 * and maps their rich port types into booking-owned types: {@link CardInfo} for the card, and a booking-owned
 * {@link Quote} whose catalog-specific bits are translated to booking's own value types (cancellation →
 * {@link CancellationSnapshot}, field type/scope → {@link BookingFields.FieldType}/{@link BookingFields.Scope}), so no
 * catalog type leaks past this gateway.
 */
@Component("cartCatalogGateway")
public class CatalogGateway {

    private final BookingPricing pricing;
    private final ExcursionCardQueries cards;

    CatalogGateway(BookingPricing pricing, ExcursionCardQueries cards) {
        this.pricing = pricing;
        this.cards = cards;
    }

    /** The live storefront card for {@code excursionId}, or empty when the excursion is not currently live. */
    public Optional<CardInfo> liveCard(UUID excursionId) {
        return cards.liveCard(excursionId).map(CatalogGateway::toCard);
    }

    /**
     * The seats still sellable for one departure right now (holds and active reservations subtracted) —
     * {@code 0} when the slot cannot be sold at all. The payment-initiation hard re-check.
     */
    public int remainingSeats(String slug, LocalDate date, String timeSlot) {
        return pricing.remainingSeats(slug, date, timeSlot);
    }

    /** Price one excursion booking; a {@link QuoteFailure} when it cannot be quoted. */
    public Result<Quote, QuoteFailure> quote(String slug, LocalDate date, String timeSlot, int adults,
            List<Integer> childrenAges, UUID areaId) {
        return pricing.quote(new BookingPricing.Request(slug, date, timeSlot, adults, childrenAges, areaId))
                .fold(quote -> Result.<Quote, QuoteFailure>success(toQuote(quote)),
                        failure -> Result.<Quote, QuoteFailure>failure(toFailure(failure)));
    }

    /**
     * Price one excursion booking, money figures only — booking fields come back empty and the amendment rule
     * defaulted, skipping their per-call enrichment reads. For the latency-sensitive quote preview; anything
     * that freezes a cart item must use {@link #quote} for the full snapshot.
     */
    public Result<Quote, QuoteFailure> quotePrice(String slug, LocalDate date, String timeSlot, int adults,
            List<Integer> childrenAges, UUID areaId) {
        return pricing.quote(new BookingPricing.Request(slug, date, timeSlot, adults, childrenAges, areaId, true))
                .fold(quote -> Result.<Quote, QuoteFailure>success(toQuote(quote)),
                        failure -> Result.<Quote, QuoteFailure>failure(toFailure(failure)));
    }

    // ── mapping ───────────────────────────────────────────────────────────────────────────────────────────

    private static CardInfo toCard(ExcursionCardQueries.ExcursionCard card) {
        return new CardInfo(card.excursionId(), card.slug(), card.title(), toKind(card.type()), card.coverImageId(),
                card.cityId(), card.supplierId(), card.meetingPointDescription(), card.meetingPointAddress());
    }

    private static ExcursionKind toKind(ExcursionCardQueries.ExcursionType type) {
        return type == ExcursionCardQueries.ExcursionType.PRIVATE ? ExcursionKind.PRIVATE : ExcursionKind.SHARED;
    }

    private static Quote toQuote(BookingPricing.Quote q) {
        BookingPricing.Quote.Cancellation policy = q.cancellation();
        CancellationSnapshot cancellation = new CancellationSnapshot(policy.id(), policy.name(),
                policy.tiers().stream()
                        .map(tier -> new CancellationSnapshot.Tier(tier.hoursBeforeDeparture(), tier.refundPercent()))
                        .toList());
        List<Quote.ChildNet> childNets = q.childNets().stream()
                .map(child -> new Quote.ChildNet(child.age(), child.net()))
                .toList();
        Quote.Transfer transfer = q.transfer() == null ? null
                : new Quote.Transfer(q.transfer().areaId(), q.transfer().available(), q.transfer().perPerson(),
                        q.transfer().total(), q.transfer().pickupEarliestMinutes(), q.transfer().pickupLatestMinutes());
        List<Quote.FieldDef> fields = q.bookingFields().stream().map(CatalogGateway::toField).toList();
        return new Quote(q.excursionId(), q.supplierId(), q.currency(), q.scheduleId(), q.priceRuleId(), q.offerId(),
                q.childrenPolicyId(), cancellation, q.adultNet(), childNets, q.net(), q.offerSaving(), transfer, fields,
                q.zoneId(), toAmendment(q.bookingFieldAmendment()), q.onRequest());
    }

    /** The quoted amendment rule as the cart's own frozen type; an absent rule takes the platform default. */
    private static BookingFieldAmendment toAmendment(BookingPricing.Quote.BookingFieldAmendment amendment) {
        if (amendment == null || amendment.policy() == null) {
            return BookingFieldAmendment.defaults();
        }
        return new BookingFieldAmendment(BookingFieldAmendment.Policy.valueOf(amendment.policy().name()),
                amendment.hoursBeforeStart());
    }

    private static Quote.FieldDef toField(BookingPricing.Quote.BookingField field) {
        return new Quote.FieldDef(field.id(), field.code(), toFieldType(field.type()), field.label(),
                field.placeholder(), field.helpText(), field.options(), field.required(), toScope(field.scope()),
                field.sortOrder(), toPrefill(field.prefillSource()));
    }

    private static BookingFields.FieldType toFieldType(BookingPricing.Quote.FieldType type) {
        return type == null ? null : switch (type) {
            case TEXT -> BookingFields.FieldType.TEXT;
            case EMAIL -> BookingFields.FieldType.EMAIL;
            case TEL -> BookingFields.FieldType.TEL;
            case DATE -> BookingFields.FieldType.DATE;
            case SELECT -> BookingFields.FieldType.SELECT;
        };
    }

    private static BookingFields.Scope toScope(BookingPricing.Quote.Scope scope) {
        return scope == BookingPricing.Quote.Scope.PER_PARTICIPANT
                ? BookingFields.Scope.PER_PARTICIPANT
                : BookingFields.Scope.PER_BOOKING;
    }

    private static Quote.Prefill toPrefill(BookingPricing.Quote.PrefillSource source) {
        return switch (source == null ? BookingPricing.Quote.PrefillSource.NONE : source) {
            case NONE -> Quote.Prefill.NONE;
            case CUSTOMER_FULL_NAME -> Quote.Prefill.CUSTOMER_FULL_NAME;
            case CUSTOMER_EMAIL -> Quote.Prefill.CUSTOMER_EMAIL;
            case CUSTOMER_PHONE -> Quote.Prefill.CUSTOMER_PHONE;
            case CUSTOMER_NATIONALITY -> Quote.Prefill.CUSTOMER_NATIONALITY;
            case CUSTOMER_BIRTHDATE -> Quote.Prefill.CUSTOMER_BIRTHDATE;
        };
    }

    private static QuoteFailure toFailure(BookingPricing.Failure failure) {
        return switch (failure) {
            case EXCURSION_NOT_FOUND -> QuoteFailure.EXCURSION_NOT_FOUND;
            case NOT_PUBLISHED -> QuoteFailure.NOT_PUBLISHED;
            case NOT_BOOKABLE -> QuoteFailure.NOT_BOOKABLE;
        };
    }

    // ── booking-owned DTOs ──────────────────────────────────────────────────────────────────────────────────

    /** The booking module's own view of a live excursion card. */
    public record CardInfo(UUID excursionId, String slug, Translated<String> title, ExcursionKind type,
            UUID coverImageId, UUID cityId, UUID supplierId, Translated<String> meetingPointDescription,
            String meetingPointAddress) {
    }

    /** How an excursion is priced / structured — booking's own copy of the catalog kind. */
    public enum ExcursionKind {
        SHARED,
        PRIVATE
    }

    /**
     * The booking module's own view of a priced quote — the supplier NET amounts + commercial reference ids, with the
     * catalog-specific bits already translated to booking's value types.
     */
    public record Quote(UUID excursionId, UUID supplierId, Currency currency, UUID scheduleId, UUID priceRuleId,
            UUID offerId, UUID childrenPolicyId, CancellationSnapshot cancellation, Money adultNet,
            List<ChildNet> childNets, Money net, Money offerSaving, Transfer transfer, List<FieldDef> bookingFields,
            /**
             * The IANA zone the departure date + slot are wall time in — frozen onto the item so every deadline
             * the booking later measures is counted back from the right moment.
             */
            String zoneId,
            /** The rule for changing those answers later, frozen onto the item with them. */
            BookingFieldAmendment bookingFieldAmendment,
            /**
             * ON-REQUEST: {@code true} when the supplier must confirm before the customer may pay. Frozen onto the
             * cart item at add time — the customer buys what they saw, whatever the excursion says later.
             */
            boolean onRequest) {

        /** One child's resolved NET at their age. */
        public record ChildNet(int age, Money net) {
        }

        /** The resolved transfer surcharge for the requested pickup area, with the pickup window (minutes before start). */
        public record Transfer(UUID areaId, boolean available, Money perPerson, Money total, int pickupEarliestMinutes,
                int pickupLatestMinutes) {
        }

        /** One custom booking field to freeze onto the cart item — type/scope already booking-owned. */
        public record FieldDef(UUID id, String code, BookingFields.FieldType type, Translated<String> label,
                Translated<String> placeholder, Translated<String> helpText, List<String> options, boolean required,
                BookingFields.Scope scope, int sortOrder, Prefill prefill) {
        }

        /** Where a booking field's value is pre-filled from at add-to-cart time. */
        public enum Prefill {
            NONE,
            CUSTOMER_FULL_NAME,
            CUSTOMER_EMAIL,
            CUSTOMER_PHONE,
            CUSTOMER_NATIONALITY,
            CUSTOMER_BIRTHDATE
        }
    }

    /** Why a booking could not be priced — booking's own mirror of the catalog failure reasons. */
    public enum QuoteFailure {
        EXCURSION_NOT_FOUND,
        NOT_PUBLISHED,
        NOT_BOOKABLE
    }
}
