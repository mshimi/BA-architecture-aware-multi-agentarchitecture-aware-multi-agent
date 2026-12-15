package com.example.demo.fulfilment.internal.application.usecase.booking;

import java.util.UUID;

/**
 * Moving a booking between the states the agreement itself can be in.
 *
 * <p>Three actions on one interface rather than three classes, because they are one concern seen from three
 * sides — every one of them answers "may anything move on this booking right now", and a caller that has one
 * of them nearly always wants the others. That is the {@code …Management} shape the codebase already uses for
 * {@code CommercialsManagement} and {@code UserStateManagementUseCase}.
 *
 * <p>Kind-agnostic on purpose, which is why it sits here and not under {@code excursion} or {@code transfer}:
 * none of the three has to ask whether there is one trip or three rides beneath it.
 *
 * <pre>
 *   OPEN ──close──▶ CLOSED ──open──▶ OPEN
 *     │               │
 *     └────block──────┴──▶ BLOCKED   (terminal — no way out)
 * </pre>
 */
public interface StatusManagement {

    /**
     * Put the booking back into play — the way out of {@code CLOSED}, and of nothing else: {@code BLOCKED}
     * is terminal. Reopening undoes nothing it finds: refunds already posted stay posted, and a customer
     * already told stays told — it only says the booking may be worked on again.
     */
    void open(String bookingReference,UUID operatorId);

    /**
     * Close the booking — everything beneath it ran its course.
     *
     * <p>An observation rather than a decision: it should hold only when nothing under the booking is still
     * open. An operator confirms what already happened; they do not declare a trip settled before it runs.
     */
    void close(String bookingReference,UUID operatorId);

    /**
     * Freeze the booking by hand — permanently. There is no way out of {@code BLOCKED}: it exists for money
     * (accounting freezes a booking when supplier payment starts), and figures money moved against may never
     * change again.
     */
    void block(String bookingReference, UUID operatorId);
}
