package com.example.demo.catalog.internal.domain.commercials.pricing;

import java.util.List;

/**
 * The make-up of a booking party — {@code adults} plus each child's age. The party is priced by the excursion's
 * rule: per-person (Shared) charges each of the {@link #pax() head count}, while group (Private) charges one flat
 * bracket chosen by the {@link #groupSize()}. Both are the whole party, derived here — a caller never supplies a
 * separate group size.
 *
 * <p>Children carry ages so child-band pricing can layer on later; for now Shared prices them at the per-person
 * rate and Private folds them into the flat bracket price.
 */
public record Party(int adults, List<Integer> childAges) {

    public Party {
        if (adults < 0) {
            throw new IllegalArgumentException("adults must be >= 0");
        }
        childAges = childAges == null ? List.of() : List.copyOf(childAges);
    }

    /** Number of participants (adults + children), used by per-person pricing. */
    public int pax() {
        return adults + childAges.size();
    }

    /** The group size that selects a group-priced (Private) rule's bracket — the whole party (its head count). */
    public int groupSize() {
        return pax();
    }
}
