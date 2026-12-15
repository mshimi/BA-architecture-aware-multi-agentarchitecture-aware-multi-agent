package com.example.demo.catalog.internal.domain.excursion.children;

import com.example.demo.catalog.internal.domain.excursion.ExcursionException;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * How children are priced on an excursion — a value object owning its own id, the {@link ChildrenPolicyUsage
 * role(s)} it fills, and an ordered set of {@link ChildAgeBand}s. Embedded on the excursion (an excursion
 * carries one policy covering {@code BOTH}/a single role, or two — one per role). Replacing a policy keeps a
 * fresh id so history stays auditable. Persisted as part of the excursion's children-policies JSON.
 *
 * <p>Invariants (enforced in the canonical constructor, so they hold for both {@link #create} and a JSON
 * reload): a non-blank name; a usage; at least one band; bands ordered by age ascending with non-overlapping
 * ranges (they need not be contiguous).
 */
public record ChildrenPolicy(UUID id, String name, ChildrenPolicyUsage usage, List<ChildAgeBand> bands)
        implements Serializable {

    public ChildrenPolicy {
        Objects.requireNonNull(id, "id must not be null");
        Objects.requireNonNull(usage, "usage must not be null");
        name = name == null ? "" : name.strip();
        if (name.isEmpty()) {
            throw new ExcursionException.InvalidChildrenPolicy("name must not be blank");
        }
        if (bands == null || bands.isEmpty()) {
            throw new ExcursionException.InvalidChildrenPolicy("at least one age band is required");
        }
        bands = List.copyOf(bands);
        int prevTo = -1;
        for (ChildAgeBand band : bands) {
            if (band.ageFrom() <= prevTo) {
                throw new ExcursionException.InvalidChildrenPolicy("age bands must not overlap");
            }
            prevTo = band.ageTo();
        }
    }

    /**
     * Build a fresh policy (new id) from a name, usage and bands. The bands are ordered canonically
     * (age ascending) and their {@code sortOrder} reassigned by position (any {@code sortOrder} the caller
     * supplied is ignored); the invariants above are then enforced by the canonical constructor.
     */
    public static ChildrenPolicy create(String name, ChildrenPolicyUsage usage, List<ChildAgeBand> bands) {
        Objects.requireNonNull(usage, "usage must not be null");
        if (bands == null || bands.isEmpty()) {
            throw new ExcursionException.InvalidChildrenPolicy("at least one age band is required");
        }
        List<ChildAgeBand> ordered = new ArrayList<>(bands);
        ordered.sort(Comparator.comparingInt(ChildAgeBand::ageFrom));
        List<ChildAgeBand> built = new ArrayList<>(ordered.size());
        for (int i = 0; i < ordered.size(); i++) {
            ChildAgeBand band = ordered.get(i);
            built.add(new ChildAgeBand(band.label(), band.ageFrom(), band.ageTo(), band.percentage(), i));
        }
        return new ChildrenPolicy(UUID.randomUUID(), name, usage, built);
    }

    public boolean coversExcursion() {
        return usage.coversExcursion();
    }

    public boolean coversTransfer() {
        return usage.coversTransfer();
    }

    /** The band covering the given age, if any (an uncovered age means the caller decides the fallback). */
    public Optional<ChildAgeBand> bandFor(int age) {
        return bands.stream().filter(band -> band.covers(age)).findFirst();
    }
}
