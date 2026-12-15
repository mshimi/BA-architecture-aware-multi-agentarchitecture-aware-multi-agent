package com.example.demo.catalog.internal.domain.commercials.pricing;

import com.example.demo.catalog.internal.domain.commercials.CommercialsException;
import jakarta.persistence.Embeddable;
import java.time.LocalDate;

/**
 * The range of departure dates a price rule covers: a required {@code from} and an optional open end
 * ({@code till} {@code null} = "from {@code from} onwards"). A value object — immutable and validated at
 * construction; it owns the "does this departure date fall inside?" check so the {@link PriceRule} stays free
 * of raw date comparisons. Embedded on the rule (columns declared by the entity via {@code @AttributeOverride}).
 */
@Embeddable
public record DepartureWindow(LocalDate from, LocalDate till) {

    public DepartureWindow {
        if (from == null) {
            throw new CommercialsException.InvalidPriceRule("a departure window start date is required");
        }
        if (till != null && till.isBefore(from)) {
            throw new CommercialsException.InvalidPriceRule("departure window end is before its start");
        }
    }

    public boolean isOpenEnded() {
        return till == null;
    }

    /** Whether the window includes the given departure date. */
    public boolean covers(LocalDate date) {
        if (date.isBefore(from)) {
            return false;
        }
        return till == null || !date.isAfter(till);
    }
}
