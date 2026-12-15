package com.example.demo.excursionref.internal.application;

import com.example.demo.excursionref.ExcursionRefException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * The one rule every bulk reorder shares: the submitted order must be a <em>permutation</em> of the whole list —
 * every existing row exactly once, nothing unknown, nothing null. Positions are then simply the list indexes, so a
 * partial list would silently push everything it left out to the front (or leave stale positions behind); the
 * arrange view always sends the full list, and anything else is a client bug worth a precise 422.
 */
final class Reorders {

    private Reorders() {
    }

    /**
     * @param kind     the noun for the message ("category", "info item", "review point")
     * @param ids      the submitted order
     * @param existing the ids of every row that must appear
     * @throws ExcursionRefException.InvalidReorder when the order is not a permutation of {@code existing}
     */
    static void requireComplete(String kind, List<UUID> ids, Set<UUID> existing) {
        if (ids == null) {
            throw new ExcursionRefException.InvalidReorder("the " + kind + " order is required");
        }
        List<String> problems = new ArrayList<>();
        if (ids.stream().anyMatch(id -> id == null)) {
            problems.add("contains a null id");
        }
        Set<UUID> seen = new HashSet<>();
        Set<UUID> duplicated = new LinkedHashSet<>();
        Set<UUID> unknown = new LinkedHashSet<>();
        for (UUID id : ids) {
            if (id == null) {
                continue;
            }
            if (!seen.add(id)) {
                duplicated.add(id);
            }
            if (!existing.contains(id)) {
                unknown.add(id);
            }
        }
        Set<UUID> missing = new LinkedHashSet<>(existing);
        missing.removeAll(seen);
        if (!duplicated.isEmpty()) {
            problems.add("duplicated " + duplicated);
        }
        if (!unknown.isEmpty()) {
            problems.add("unknown " + unknown);
        }
        if (!missing.isEmpty()) {
            problems.add("missing " + missing);
        }
        if (!problems.isEmpty()) {
            throw new ExcursionRefException.InvalidReorder("the " + kind + " order must list every " + kind
                    + " exactly once — expected " + existing.size() + " ids, got " + ids.size() + ": "
                    + String.join("; ", problems));
        }
    }
}
