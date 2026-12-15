package com.example.demo.catalog.internal.domain.excursion.children;

import com.example.demo.catalog.internal.domain.excursion.ExcursionException;
import java.io.Serializable;

/**
 * The price for children in a specific inclusive age range within a {@link ChildrenPolicy}:
 * {@code percentage} is the fraction of the adult price-per-person the child pays (0 = free, 100 = full).
 * {@code sortOrder} is the band's position in the policy's canonical (age-ascending) ordering. A pure value
 * stored as part of the policy's JSON; bands within a policy must not overlap.
 */
public record ChildAgeBand(String label, int ageFrom, int ageTo, int percentage, int sortOrder)
        implements Serializable {

    public ChildAgeBand {
        if (ageFrom < 0 || ageTo < ageFrom || percentage < 0 || percentage > 100) {
            throw new ExcursionException.InvalidChildrenPolicy(
                    "band requires 0 <= ageFrom <= ageTo and percentage in [0,100]");
        }
        label = label == null ? "" : label.strip();
    }

    /** Whether the band applies to the given age (inclusive range). */
    public boolean covers(int age) {
        return age >= ageFrom && age <= ageTo;
    }
}
