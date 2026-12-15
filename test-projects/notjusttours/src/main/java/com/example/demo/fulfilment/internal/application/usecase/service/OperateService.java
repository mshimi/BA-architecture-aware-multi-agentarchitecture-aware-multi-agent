package com.example.demo.fulfilment.internal.application.usecase.service;

import com.example.demo.fulfilment.internal.domain.cancellation.ActorRole;
import com.example.demo.fulfilment.internal.domain.lifecycle.SupplierState;
import com.example.demo.fulfilment.internal.domain.service.OperationOutcome;
import com.example.demo.shared.domain.money.Money;
import java.time.LocalTime;
import java.util.UUID;

/**
 * The operational actions on one service — six verbs on one interface, because they are one concern seen
 * from six sides (the {@code …Management} shape {@code StatusManagement} already uses): every one of them
 * changes what is true about one sold thing, refuses while the booking is {@code CLOSED} or {@code BLOCKED},
 * and announces nothing yet (see {@code fulfilment/docs/actions.md} — the silence is a recorded gap, not an
 * oversight).
 *
 * <p>Every method returns the {@link OperationOutcome}: {@code changed} is the difference between "done" and
 * "was already so", and callers surfacing a screen want to say which.
 *
 * <p>{@code serviceId} names a transfer's ride and is ignored by an excursion — pass what the view showed.
 */
public interface OperateService {

    /**
     * Move the conversation with the service's supplier one step — {@code DRAFT→SENT→INFORMED→ACCEPTED},
     * {@code DECLINED} from any engaged state, and back to {@code DRAFT} from anywhere (a reset, and the only
     * way out of {@code DECLINED}). The ladder itself is {@code SupplierState}'s; an illegal step refuses
     * there.
     */
    OperationOutcome moveSupplier(String bookingReference, UUID serviceId, SupplierState.Status to,
            String note, UUID operatorId);

    /**
     * The service ran and the customer was on it. Refused before its moment has passed — a trip by its DAY,
     * a ride by its precise moment (see the actions doc for why the two kinds gate differently).
     */
    OperationOutcome complete(String bookingReference, UUID serviceId, String note, UUID operatorId);

    /**
     * It stood ready and the customer did not come. The money defaults invert from a cancellation — the
     * service RAN, so {@code null} figures mean the customer keeps paying and the supplier keeps being paid;
     * a refund here is a decision, recorded beside who made it.
     */
    OperationOutcome markNoShow(String bookingReference, UUID serviceId, Money refundToCustomer,
            Money stillOwedToSupplier, String note, UUID operatorId);

    /**
     * Correct one traveller's checkout answer. The frozen amendment window binds a {@code CUSTOMER}; an
     * office actor is correcting a record, not making an amendment, and is not gated — which is why this one
     * takes the role instead of assuming it.
     */
    OperationOutcome answerBookingField(String bookingReference, UUID serviceId, String code,
            int participantIndex, String value, UUID actorId, ActorRole role);


    /**
     * Record the collection time the supplier organised. Lands on the trip's pickup for an excursion
     * (refused when none was bought) and on the ride itself for a transfer; a second set lands
     * {@code ADJUSTED}, which is what a "tell the customer again" queue reads.
     */
    OperationOutcome setPickupTime(String bookingReference, UUID serviceId, LocalTime time, String note,
            UUID operatorId);

    /**
     * The moved collection time has been seen and handled — {@code ADJUSTED} reads {@code SET} again and
     * the "tell the customer again" queue clears. A time nobody moved acknowledges as "was already so"
     * ({@code changed} false), never as an error — queues get double-clicked.
     */
    OperationOutcome acknowledgePickupChange(String bookingReference, UUID serviceId, String note,
            UUID operatorId);
}
