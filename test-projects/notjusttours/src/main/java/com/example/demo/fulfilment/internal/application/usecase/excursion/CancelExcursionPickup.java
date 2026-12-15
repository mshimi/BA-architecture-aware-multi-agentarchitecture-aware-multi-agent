package com.example.demo.fulfilment.internal.application.usecase.excursion;

import com.example.demo.fulfilment.internal.domain.cancellation.CancellationReason;
import java.util.UUID;

/**
 * Drop the hotel pickup and keep the excursion — the customer makes their own way to the meeting point.
 *
 * <p>Kind-shaped like everything in this package: only an excursion has a pickup hanging off its trip. The
 * agreement is untouched — the trip stands, the booking stays {@code LIVE}, no cancellation event goes out.
 * What moves is money: the trip's totals shed the pickup's share, and the customer is owed whatever the
 * ladder frozen onto the TRIP still allowed (a pickup has no policy of its own).
 *
 * <p>Refused by the domain when the excursion was sold with the pickup {@code REQUIRED} — judged by what was
 * frozen at sale, never by what the excursion says today. Cancelling the whole booking is then still open.
 */
public interface CancelExcursionPickup {

    /**
     * Cancel the pickup of the booking known by {@code bookingReference}.
     *
     * @return whether anything was called off — {@code false} means no pickup was bought, or it already was
     *         cancelled (the first answer stands)
     */
    boolean cancel(String bookingReference, UUID operatorId, CancellationReason reason, String note);
}
