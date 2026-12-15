package com.example.demo.fulfilment.internal.application.usecase.transfer;

import com.example.demo.fulfilment.internal.domain.cancellation.CancellationReason;
import java.util.UUID;

/**
 * Drop ONE leg of a transfer; the others stand — the difference that shapes the whole transfer side. The
 * ride settles against its own frozen policy and its own day, in its own company's currency, and a
 * whole-booking cancellation afterwards simply skips it.
 *
 * <p>The operator's surface over {@code TransferBooking.cancelRide}; the customer's own — owner-scoped and
 * moment-gated — is {@link CancelTransferBooking#cancelRide}.
 */
public interface CancelRide {

    /**
     * Cancel the ride {@code rideId} of the booking known by {@code bookingReference}.
     *
     * @param bookingReference the {@code BKG-XXXXXX} reference
     * @param rideId           which leg — a transfer operation must always name its ride
     * @param operatorId       who called it off
     * @param reason           the structured why
     * @param note             the operator's own words, optional
     */
    void cancel(String bookingReference, UUID rideId, UUID operatorId, CancellationReason reason, String note);
}
