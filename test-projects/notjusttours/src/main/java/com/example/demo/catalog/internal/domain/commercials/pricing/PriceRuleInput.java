package com.example.demo.catalog.internal.domain.commercials.pricing;

import java.time.LocalDate;
import java.util.List;

/**
 * Raw input for building a {@link PriceRule}. The pricing structure is chosen from the excursion's type, so
 * {@code brackets} must be empty for Shared and non-empty for Private; {@code pricePerPerson} is used only for
 * Shared. Amounts are decimal strings, built in the excursion's currency. The window and start-time inputs are
 * validated by the corresponding value objects.
 */
public record PriceRuleInput(
        String pricePerPerson,
        List<GroupBracketInput> brackets,
        LocalDate startFrom,
        LocalDate startTill,
        LocalDate bookingFrom,
        LocalDate bookingTill,
        List<String> startTimes,
        int priority) {

    public PriceRuleInput {
        brackets = brackets == null ? List.of() : List.copyOf(brackets);
        startTimes = startTimes == null ? List.of() : List.copyOf(startTimes);
    }
}
