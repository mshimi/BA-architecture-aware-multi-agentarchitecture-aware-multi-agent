package com.example.demo.fulfilment.internal.domain.service;

import java.util.UUID;

/**
 * What an operation came to.
 *
 * <p>Carries the command back rather than a description of it, so the booking above can decide what the world
 * hears by switching on the same sealed type the routing table switched on — and so adding an operation makes
 * the compiler visit the announcing side too, not just the applying side.
 *
 * <p>{@code changed} is the difference between "done" and "was already so". Operations arrive from events and
 * from operator screens alike, and both can legitimately ask twice; announcing a no-op would tell the world
 * something happened when nothing did.
 */
public record OperationOutcome(UUID serviceId, ServiceOperation applied, boolean changed) {

    public static OperationOutcome changed(UUID serviceId, ServiceOperation applied) {
        return new OperationOutcome(serviceId, applied, true);
    }

    /** Nothing moved — the service was already where the command asked it to be. */
    public static OperationOutcome unchanged(UUID serviceId, ServiceOperation applied) {
        return new OperationOutcome(serviceId, applied, false);
    }
}
