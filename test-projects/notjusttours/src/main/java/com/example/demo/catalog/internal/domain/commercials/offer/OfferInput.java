package com.example.demo.catalog.internal.domain.commercials.offer;

import java.time.LocalDate;
import java.util.List;

/**
 * Raw input for building an {@link Offer}. The fields used depend on {@code kind}: {@code percent} for
 * percentage / early-booking, {@code amount} (a decimal string in the excursion's currency) for fixed-price /
 * minus-price, plus {@code daysBefore} for early-booking. Every window bound is required; {@code startTimes} is
 * optional (empty = every slot).
 */
public record OfferInput(
        OfferKind kind,
        int percent,
        String amount,
        int daysBefore,
        LocalDate startFrom,
        LocalDate startTill,
        LocalDate bookingFrom,
        LocalDate bookingTill,
        List<String> startTimes,
        int priority) {

    public OfferInput {
        startTimes = startTimes == null ? List.of() : List.copyOf(startTimes);
    }
}
