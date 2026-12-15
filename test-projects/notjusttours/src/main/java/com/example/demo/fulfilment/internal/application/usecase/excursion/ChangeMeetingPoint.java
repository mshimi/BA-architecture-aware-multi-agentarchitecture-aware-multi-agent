package com.example.demo.fulfilment.internal.application.usecase.excursion;

import com.example.demo.fulfilment.internal.domain.excursion.MeetingPoint;
import java.util.UUID;

/**
 * Move where the group forms — the pier closed for works, the coach cannot reach the old square.
 *
 * <p>Kind-shaped: only an excursion has a meeting point, which is why this is not a {@code ServiceOperation}
 * case every kind would have to refuse. The snapshot's copy — what the customer was shown when they bought —
 * is never touched; only the trip's own "where to go" moves, and the two diverge exactly here.
 *
 * <p>Refused by the domain while a pickup stands: that customer is collected from their hotel and never goes
 * to a meeting point. Cancel the pickup first if that is really the intent — it is a decision with money
 * attached and must not happen as a side effect of an address edit.
 */
public interface ChangeMeetingPoint {

    /** Move the meeting point of the booking known by {@code bookingReference} to {@code moved}. */
    void change(String bookingReference, MeetingPoint moved, UUID operatorId);
}
