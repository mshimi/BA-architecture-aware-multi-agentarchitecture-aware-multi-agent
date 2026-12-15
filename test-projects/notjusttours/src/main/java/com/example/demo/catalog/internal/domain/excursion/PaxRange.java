package com.example.demo.catalog.internal.domain.excursion;

import jakarta.persistence.Embeddable;
import java.io.Serializable;

/**
 * The allowed party size for an excursion: a minimum ({@code >= 1}) and an optional open-ended maximum
 * ({@code null} = no upper limit). A value object; a freshly created excursion starts {@code 1..open}.
 */
@Embeddable
public record PaxRange(int minPax, Integer maxPax) implements Serializable {

    public PaxRange {
        if (minPax < 1) {
            throw new ExcursionException.InvalidPaxRange("minPax must be >= 1");
        }
        if (maxPax != null && maxPax < minPax) {
            throw new ExcursionException.InvalidPaxRange("maxPax must be >= minPax");
        }
    }

    /** The party size a freshly created excursion starts with: 1+, open-ended. */
    public static PaxRange defaultRange() {
        return new PaxRange(1, null);
    }

    public boolean openEnded() {
        return maxPax == null;
    }

    /** Whether the given party size is within the allowed range. */
    public boolean covers(int pax) {
        return pax >= minPax && (maxPax == null || pax <= maxPax);
    }
}
