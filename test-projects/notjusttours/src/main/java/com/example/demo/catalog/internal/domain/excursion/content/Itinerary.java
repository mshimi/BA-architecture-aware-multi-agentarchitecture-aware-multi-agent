package com.example.demo.catalog.internal.domain.excursion.content;

import com.example.demo.language.Language;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * The ordered list of {@link ItineraryStep}s for an {@link Excursion} — order is the list position. A nested
 * part of {@link ExcursionContent}. Immutable: the list is defensively copied on construction.
 */
public record Itinerary(List<ItineraryStep> steps) implements Serializable, Localized {

    public Itinerary {
        steps = (steps == null) ? List.of() : List.copyOf(steps);
    }

    /** The languages every step is translated in (an empty list vacuously covers all). */
    @Override
    public Set<Language> getLanguages() {
        Set<Language> result = new HashSet<>(EnumSet.allOf(Language.class));
        for (ItineraryStep step : steps) {
            result.retainAll(step.getLanguages());
        }
        return result;
    }

    /**
     * Build an {@link Itinerary} from a list of per-step raw texts: each entry becomes an {@link ItineraryStep}
     * whose {@code order} is its position in the list. Used to (re)build the itinerary on create / update — a
     * removed step is simply left out of the input list.
     */
    public static Itinerary of(List<ItineraryStep.Texts> steps) {
        Objects.requireNonNull(steps, "steps must not be null");
        List<ItineraryStep> built = new ArrayList<>();
        for (int order = 0; order < steps.size(); order++) {
            ItineraryStep.Texts step = steps.get(order);
            built.add(ItineraryStep.of(step.title(), step.description(), order));
        }
        return new Itinerary(built);
    }
}