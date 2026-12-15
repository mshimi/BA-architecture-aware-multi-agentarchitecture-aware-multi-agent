package com.example.demo.getyourguide.internal.application.usecases;

import com.example.demo.getyourguide.internal.domain.shared.ParticipantConfiguration;
import com.example.demo.getyourguide.internal.domain.shared.ParticipantLine;
import java.util.Comparator;
import java.util.LinkedHashMap;

/**
 * One canonical shape for a requested party, shared by reserve and book so that retries,
 * reordered items and repeated GROUP items of different sizes compare equal when they mean
 * the same thing. GetYourGuide sends one item per group, so repeated categories are legitimate.
 */
final class Parties {
    private Parties() {
    }

    /** Merges repeated lines of one category and group size, then orders them deterministically. */
    static ParticipantConfiguration canonical(ParticipantConfiguration party) {
        var merged = new LinkedHashMap<String, ParticipantLine>();
        for (var line : party.lines()) {
            var key = line.category().name() + ":" + line.groupSize();
            merged.merge(key, line, (a, b) -> new ParticipantLine(a.category(), a.count() + b.count(), a.groupSize()));
        }
        return new ParticipantConfiguration(merged.values().stream()
                .sorted(Comparator.comparing((ParticipantLine p) -> p.category().name())
                        .thenComparing(p -> p.groupSize() == null ? -1 : p.groupSize()))
                .toList());
    }
}
