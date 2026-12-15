package com.example.demo.catalog.internal.domain.excursion;

import jakarta.persistence.Embeddable;
import java.io.Serializable;

/**
 * Whether children may join an excursion and the minimum participation age. A value object enforcing the
 * rule: when children are not allowed a minimum age must be set (the adults-only gate age); when they are
 * allowed a minimum age is optional. A negative minimum age is never valid. A freshly created excursion
 * starts {@code allowed} with no minimum age.
 */
@Embeddable
public record ChildAdmission(boolean childrenAllowed, Integer minAge) implements Serializable {

    public ChildAdmission {
        if (minAge != null && minAge < 0) {
            throw new ExcursionException.InvalidChildAdmission("minAge must be >= 0");
        }
        if (!childrenAllowed && minAge == null) {
            throw new ExcursionException.InvalidChildAdmission("minAge is required when children are not allowed");
        }
    }

    /** What a freshly created excursion starts with: children allowed, no minimum age. */
    public static ChildAdmission defaultAdmission() {
        return new ChildAdmission(true, null);
    }
}
