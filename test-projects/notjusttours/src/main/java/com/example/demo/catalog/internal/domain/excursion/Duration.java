package com.example.demo.catalog.internal.domain.excursion;

import jakarta.persistence.Embeddable;
import java.io.Serializable;

/**
 * The length of an excursion in minutes (strictly positive). A value object; optional on the excursion
 * (absent until set). Named for the domain concept — not {@link java.time.Duration}.
 */
@Embeddable
public record Duration(int minutes) implements Serializable {

    public Duration {
        if (minutes <= 0) {
            throw new ExcursionException.InvalidDuration("minutes must be > 0");
        }
    }
}
