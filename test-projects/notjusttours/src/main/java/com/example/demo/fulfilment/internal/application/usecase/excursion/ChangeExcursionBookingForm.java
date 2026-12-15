package com.example.demo.fulfilment.internal.application.usecase.excursion;

import java.util.List;
import java.util.UUID;

/**
 * The customer restates answers on their own excursion booking's form — several at once, as a form submits:
 * all land or none do (the shared transaction is what makes a bad line roll the others back).
 *
 * <p>Kind-shaped: an excursion has one trip and the answers live on it, so nothing here names a service.
 * The transfer counterpart is {@code transfer.ChangeBookingForm}, which must name its ride.
 *
 * <p>Owner-scoped like every customer action, and gated per answer by the <strong>frozen amendment
 * rule</strong> — the promise the customer booked under, and exactly what the detail view's
 * {@code details.amendment.allowed} renders. A shut window refuses with the backend's own sentence.
 */
public interface ChangeExcursionBookingForm {

    /**
     * Restate {@code answers} on the booking known by {@code bookingReference}, as {@code customerId}.
     *
     * @param answers the corrected answers — the questions themselves never change; a blank value clears
     *                the slot rather than storing an empty string
     */
    void change(String bookingReference, List<Answer> answers, UUID customerId);

    /** One corrected answer: which question, whose slot (0-based, adults first), and what came back. */
    record Answer(String code, int participantIndex, String value) {
    }
}
