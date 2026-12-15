package com.example.demo.catalog.internal.domain.commercials.schedule;

import com.example.demo.catalog.internal.domain.commercials.CommercialsException;
import jakarta.persistence.Embeddable;
import java.time.LocalDate;

/**
 * The optional date window a schedule's pattern is bounded to — orthogonal to the pattern itself. Both ends are
 * optional: a schedule may run forever, from a date, until a date, or strictly within a range. Embedded on the
 * schedule (columns declared by the entity via {@code @AttributeOverride}); an all-absent season reads back as
 * {@code null}.
 */
@Embeddable
public record Season(LocalDate from, LocalDate until) {

    public Season {
        if (from != null && until != null && until.isBefore(from)) {
            throw new CommercialsException.InvalidSchedule("season end is before its start");
        }
    }

    public boolean isBounded() {
        return from != null && until != null;
    }

    /** Whether the given date falls within the season. */
    public boolean covers(LocalDate date) {
        if (from != null && date.isBefore(from)) {
            return false;
        }
        return until == null || !date.isAfter(until);
    }
}
