package com.example.demo.fulfilment.internal.application.usecase.booking;

import com.example.demo.fulfilment.internal.domain.cancellation.CancellationReason;
import java.util.UUID;

/**
 * Call the whole purchase off — the operator's surface.
 *
 * <p>The other axis from {@link StatusManagement}: that one moves how the <em>work</em> stands
 * ({@code BookingState}), this one ends the <em>agreement</em> ({@code AgreementStatus}:
 * {@code LIVE → CANCELLED}) — and it is terminal: reopening the booking afterwards does not bring the
 * agreement back. {@code BookingState} is deliberately left alone — a called-off booking is where the work
 * STARTS: a refund to pay, a supplier to tell, a voucher to withdraw.
 *
 * <p>A kind-blind surface over a kind-shaped act, which is why it may sit here: the caller calls off the
 * purchase by its reference and never asks what is beneath. How it comes apart — one trip whose life is the
 * booking's own, or several rides that each settle with their own company in their own currency — is the
 * aggregate's business, and exactly why {@code Booking.cancel()} is abstract.
 *
 * <p>The customer's own surface is the kind-shaped {@code excursion.CancelExcursionBooking}, which adds the
 * owner scope and the departure-moment gate; this one is for the office, which may still record a same-day
 * cancellation after the boat has left — reconciling the day is their job.
 */
public interface CancelBooking {

    /**
     * Cancel the booking known by {@code bookingReference}.
     *
     * @param bookingReference the {@code BKG-XXXXXX} reference the world knows the booking by
     * @param operatorId       who called it off
     * @param reason           the structured why — what the customer reads in their own language
     * @param note             the operator's own words, for colleagues; optional, never shown to the customer
     */
    void cancel(String bookingReference, UUID operatorId, CancellationReason reason, String note);
}
