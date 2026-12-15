package com.example.demo.catalog.internal.web.views;

import com.example.demo.catalog.internal.domain.commercials.RateCalendar;
import com.example.demo.shared.domain.money.Currency;
import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * The response view for {@link CheapestRateUseCase} — the showcase "from" departure: the single cheapest bookable
 * departure across the rate window. It is exactly one calendar departure, so it carries the shared
 * {@link RateCalendarView.Departure} shape beside its {@link #currency}.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record CheapestRateView(Currency currency, RateCalendarView.Departure departure) {

    public static CheapestRateView of(RateCalendar.Departure departure) {
        return new CheapestRateView(departure.perPersonBase().currency(), RateCalendarView.departureOf(departure));
    }
}