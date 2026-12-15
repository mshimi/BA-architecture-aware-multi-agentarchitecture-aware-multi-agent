package com.example.demo.fulfilment.internal.domain.agreement;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Collects what is stopping a booking from closing.
 *
 * <p>One instance per question, passed down to each {@link ClosureReadiness} beneath the booking, then read and
 * discarded. It is not a bean, not shared, and holds no rules of its own — every rule lives in the service that
 * reports into it, because only the service knows what its own supplier state means.
 *
 * <p>The accumulator shape is what makes a transfer booking work: four rides each report into the same checker,
 * and the operator gets a list naming which rides are unfinished rather than a single {@code false}.
 */
public final class ClosureChecker {

    private final List<Unfinished> unfinished = new ArrayList<>();

    /** One thing standing in the way — what is wrong, and which service it is wrong on. */
    public record Unfinished(UUID serviceId, ClosureRequirement requirement) {
    }

    /** Report a requirement not met. Called by the services; nothing else has business here. */
    public void require(UUID serviceId, ClosureRequirement requirement) {
        unfinished.add(new Unfinished(serviceId, requirement));
    }

    /** Whether everything beneath the booking has run its course. */
    public boolean isClosable() {
        return unfinished.isEmpty();
    }

    /** Everything outstanding, in the order it was reported — empty when the booking may close. */
    public List<Unfinished> unfinished() {
        return List.copyOf(unfinished);
    }
}
