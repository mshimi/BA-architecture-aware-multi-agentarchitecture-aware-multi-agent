package com.example.demo.catalog.internal.web.admin;

import com.example.demo.catalog.internal.application.usecases.commercial.quoting.BookingQuoteUseCase;
import com.example.demo.catalog.internal.application.usecases.commercial.quoting.CheapestRateUseCase;
import com.example.demo.catalog.internal.application.usecases.commercial.quoting.QuotingException;
import com.example.demo.catalog.internal.application.usecases.commercial.quoting.QuotingRules;
import com.example.demo.catalog.internal.application.usecases.commercial.quoting.RatesForPeriodUseCase;
import com.example.demo.catalog.internal.web.inputs.QuoteBookingRequest;
import com.example.demo.catalog.internal.web.views.BookingQuoteView;
import com.example.demo.catalog.internal.web.views.CheapestRateView;
import com.example.demo.catalog.internal.web.views.RateCalendarView;
import com.example.demo.shared.domain.Result;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Admin quoting API for an excursion's commercials ({@code /api/admin/excursions/{id}/commercials}; ROLE_ADMIN):
 * the rate calendar over a range, the cheapest "from" departure, and a single booking's full NET breakdown. Each
 * goes through a quoting use case over the loaded commercials aggregate and maps its domain result to the matching
 * per-use-case view ({@link RateCalendarView} / {@link CheapestRateView} / {@link BookingQuoteView}). The two
 * calendar reads may be tuned with the {@code applyOffer} / {@code applyRelease} / {@code ignorePublished} /
 * {@code bookingDate} query params (defaults are the live customer view). Domain failures are mapped by
 * {@code QuotingExceptionAdvice}.
 */
@RestController
@RequestMapping("/api/admin/excursions/{id}/commercials")
class QuotingAdminController {

    private final RatesForPeriodUseCase ratesForPeriod;
    private final CheapestRateUseCase cheapestRate;
    private final BookingQuoteUseCase bookingQuote;

    private final java.time.Clock clock;

    QuotingAdminController(RatesForPeriodUseCase ratesForPeriod, CheapestRateUseCase cheapestRate,
            BookingQuoteUseCase bookingQuote, java.time.Clock clock) {
        this.ratesForPeriod = ratesForPeriod;
        this.cheapestRate = cheapestRate;
        this.bookingQuote = bookingQuote;
        this.clock = clock;
    }

    @GetMapping("/rates")
    RateCalendarView rates(@PathVariable UUID id,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "true") boolean applyOffer,
            @RequestParam(defaultValue = "true") boolean applyRelease,
            @RequestParam(defaultValue = "false") boolean ignorePublished,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate bookingDate) {
        QuotingRules rules = QuotingRules.forAdmin(applyOffer, applyRelease, ignorePublished, bookingDate,
                com.example.demo.shared.domain.time.BusinessTime.today(clock));
        return RateCalendarView.of(
                orThrow(ratesForPeriod.execute(RatesForPeriodUseCase.Command.of(id, from, to, rules))));
    }

    @GetMapping("/rates/cheapest")
    ResponseEntity<CheapestRateView> cheapest(@PathVariable UUID id,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(defaultValue = "true") boolean applyOffer,
            @RequestParam(defaultValue = "true") boolean applyRelease,
            @RequestParam(defaultValue = "false") boolean ignorePublished,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate bookingDate) {
        QuotingRules rules = QuotingRules.forAdmin(applyOffer, applyRelease, ignorePublished, bookingDate,
                com.example.demo.shared.domain.time.BusinessTime.today(clock));
        return ResponseEntity.of(orThrow(cheapestRate.execute(CheapestRateUseCase.Command.of(id, from, rules)))
                .map(CheapestRateView::of));
    }

    /**
     * Price one booking: the full NET breakdown (per-adult + child fares or the whole-group flat, the transfer
     * surcharge for the requested pickup area, the grand total, and the children policies that priced the party).
     * The {@link BookingQuoteUseCase} loads the commercials and lets the aggregate layer the excursion policies on.
     * 404 when the excursion has no commercials; otherwise a booking that cannot be quoted maps to the reason's
     * status ({@code QuotingExceptionAdvice}) — 400 bad start time, 404 no departure that day, 409 stop-sale / not
     * yet released / sold out, 422 no price or required transfer with no pickup area. The booking date is taken from
     * the request body (defaults to today).
     */
    @PostMapping("/price")
    BookingQuoteView price(@PathVariable UUID id, @Valid @RequestBody QuoteBookingRequest request,
            @RequestParam(defaultValue = "false") boolean ignorePublished) {
        return BookingQuoteView.of(orThrow(bookingQuote.execute(
                BookingQuoteUseCase.Command.of(id, request.toBookingRequest(com.example.demo.shared.domain.time.BusinessTime.today(clock)), ignorePublished))));
    }

    /** The success value, or re-throw the {@link QuotingException} for {@code QuotingExceptionAdvice} to map. */
    private static <S> S orThrow(Result<S, QuotingException> result) {
        return result.fold(value -> value, failure -> {
            throw failure;
        });
    }
}