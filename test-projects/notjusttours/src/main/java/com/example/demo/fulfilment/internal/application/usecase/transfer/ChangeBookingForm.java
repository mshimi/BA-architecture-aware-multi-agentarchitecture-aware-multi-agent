package com.example.demo.fulfilment.internal.application.usecase.transfer;

import com.example.demo.fulfilment.internal.domain.cancellation.ActorRole;
import com.example.demo.fulfilment.internal.domain.transfer.RideOperation;
import java.util.List;
import java.util.UUID;

/**
 * Restate answers on one ride's booking form — several at once, as a form submits: all land or none do.
 *
 * <p>The single-answer, amendment-rule-gated correction lives on the kind-agnostic
 * {@code service.OperateService.answerBookingField}; this one is the transfer's own form change, under the
 * same 12-hour window as {@link ChangeFlightDetails} — and with the same {@code ADMIN} exemption, for the
 * same reason: the office is correcting a record, not making an amendment.
 */
public interface ChangeBookingForm {

    /**
     * Restate {@code answers} on ride {@code rideId} of the booking known by {@code bookingReference}.
     *
     * @param answers the corrected answers — the questions themselves never change
     * @param actorId who is asking
     * @param role    in what capacity — {@code ADMIN} bypasses the 12-hour window, nobody else does
     */
    void change(String bookingReference, UUID rideId, List<RideOperation.ChangeBookingForm.Answer> answers,
            UUID actorId, ActorRole role);

    /**
     * The same act as the signed-in customer: owner-scoped (a foreign reference answers like a missing one),
     * always {@code CUSTOMER}-role — so the 12-hour window always binds.
     */
    void changeAsCustomer(String bookingReference, UUID rideId,
            List<RideOperation.ChangeBookingForm.Answer> answers, UUID customerId);
}
