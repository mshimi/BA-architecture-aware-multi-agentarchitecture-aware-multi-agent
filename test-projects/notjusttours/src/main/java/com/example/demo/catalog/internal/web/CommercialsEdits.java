package com.example.demo.catalog.internal.web;

import com.example.demo.catalog.internal.domain.commercials.CommercialsException;
import com.example.demo.catalog.internal.domain.commercials.offer.OfferInput;
import com.example.demo.catalog.internal.domain.commercials.pricing.GroupBracketInput;
import com.example.demo.catalog.internal.domain.commercials.pricing.PriceRuleInput;
import com.example.demo.catalog.internal.domain.commercials.schedule.ScheduleInput;
import com.example.demo.catalog.internal.domain.commercials.stopsale.PeriodInput;
import com.example.demo.catalog.internal.domain.commercials.stopsale.StopSaleInput;
import com.example.demo.catalog.internal.web.inputs.AddStopSaleRequest;
import com.example.demo.catalog.internal.web.inputs.IntroducePriceRuleRequest;
import com.example.demo.catalog.internal.web.inputs.LaunchOfferRequest;
import com.example.demo.catalog.internal.web.inputs.OpenScheduleRequest;
import com.example.demo.shared.domain.Result;
import java.util.List;
import org.springframework.http.ResponseEntity;

/**
 * Shared helpers for the commercials edit controllers — the commercials-side counterpart of {@link ExcursionEdits}:
 * the {@code Result → response/throw} mappers and the web-input → domain-VO conversions (more are added here as
 * the commercials write endpoints — price rules, stop-sales, offers — are introduced).
 */
public final class CommercialsEdits {

    private CommercialsEdits() {
    }

    /** 204 on success; on failure re-throw the domain exception for {@link CommercialsExceptionAdvice} to map. */
    public static ResponseEntity<Void> noContent(Result<Void, CommercialsException> result) {
        return switch (result) {
            case Result.Success<Void, CommercialsException> ignored -> ResponseEntity.noContent().build();
            case Result.Failure<Void, CommercialsException> failure -> throw failure.error();
        };
    }

    /** The success value, or re-throw the domain exception for {@link CommercialsExceptionAdvice} to map. */
    public static <T> T orThrow(Result<T, CommercialsException> result) {
        return switch (result) {
            case Result.Success<T, CommercialsException> success -> success.value();
            case Result.Failure<T, CommercialsException> failure -> throw failure.error();
        };
    }

    /** Map an {@link OpenScheduleRequest} to the domain {@link ScheduleInput} (a null interval defaults to 1). */
    public static ScheduleInput toScheduleInput(OpenScheduleRequest request) {
        return new ScheduleInput(
                request.pattern(),
                request.weekdays(),
                request.interval() == null ? 1 : request.interval(),
                request.dates(),
                request.seasonFrom(),
                request.seasonUntil(),
                request.startTimes(),
                request.capacity(),
                request.seats(),
                request.leadHours(),
                request.horizonDays());
    }

    /** Map an {@link AddStopSaleRequest} to the domain {@link StopSaleInput} (its periods to {@link PeriodInput}s). */
    public static StopSaleInput toStopSaleInput(AddStopSaleRequest request) {
        List<PeriodInput> periods = request.periods() == null ? List.of()
                : request.periods().stream()
                        .map(p -> new PeriodInput(p.from(), p.to(), p.startTimes()))
                        .toList();
        return new StopSaleInput(periods, request.reason());
    }

    /** Map an {@link IntroducePriceRuleRequest} to the domain {@link PriceRuleInput} (its brackets to VOs). */
    public static PriceRuleInput toPriceRuleInput(IntroducePriceRuleRequest request) {
        List<GroupBracketInput> brackets = request.brackets() == null ? List.of()
                : request.brackets().stream()
                        .map(b -> new GroupBracketInput(b.paxFrom(), b.paxTo(), b.basePrice(), b.pricePerPerson()))
                        .toList();
        return new PriceRuleInput(
                request.pricePerPerson(),
                brackets,
                request.startFrom(),
                request.startTill(),
                request.bookingFrom(),
                request.bookingTill(),
                request.startTimes(),
                orZero(request.priority()));
    }

    /** Map a {@link LaunchOfferRequest} to the domain {@link OfferInput} (omitted optional numbers read as 0). */
    public static OfferInput toOfferInput(LaunchOfferRequest request) {
        return new OfferInput(
                request.kind(),
                orZero(request.percent()),
                request.amount(),
                orZero(request.daysBefore()),
                request.startFrom(),
                request.startTill(),
                request.bookingFrom(),
                request.bookingTill(),
                request.startTimes(),
                orZero(request.priority()));
    }

    /** An omitted optional number reads as 0 — the requests box these so a missing field can bind at all. */
    private static int orZero(Integer value) {
        return value == null ? 0 : value;
    }
}