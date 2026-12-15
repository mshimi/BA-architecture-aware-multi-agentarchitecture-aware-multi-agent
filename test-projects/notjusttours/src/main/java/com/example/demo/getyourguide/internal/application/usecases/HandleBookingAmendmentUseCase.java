package com.example.demo.getyourguide.internal.application.usecases;

import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.BookingView;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.Failure;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.ReservationView;
import com.example.demo.getyourguide.internal.domain.booking.SupplierBookingReference;
import com.example.demo.shared.domain.Result;

/**
 * UC-16 - Coordinate the separate steps of a booking replacement.
 *
 * <p>This is local orchestration of reserve, confirm and cancel, not a new GYG endpoint
 * or an in-place edit. A replacement reuses the GYG booking reference but obtains its
 * own reservation and supplier booking references. Each step is independently retryable.
 * Retain old snapshots and capacity until the old booking's cancellation actually arrives;
 * do not automatically cancel it when the replacement confirms. Cancellation of the old
 * booking requires a validated confirmed replacement in this orchestration. Confirming
 * replacement capacity may temporarily require both commitments to fit.
 *
 * <p>Contract only. Implementations, validation and transaction handling are deferred.
 * See the module's docs/use-cases.md, UC-16.
 */
public interface HandleBookingAmendmentUseCase {

    /** Handles the incoming replacement reservation without changing the previous booking. */
    Result<ReservationView, Failure> reserveReplacement(ReserveReplacement command);

    /** Confirms replacement with stable tickets; the previous booking remains committed. */
    Result<BookingView, Failure> confirmReplacement(ConfirmReplacement command);

    /** Handles the old-booking cancellation after verifying the replacement relationship. */
    Result<CancelBookingUseCase.Response, Failure> cancelPrevious(CancelPrevious command);

    /** Prior booking and the new reservation request must share remote ownership. */
    record ReserveReplacement(SupplierBookingReference previousBooking,
                              ReserveDepartureUseCase.Command reservation) {}

    /** Replacement confirmation remains a separate operation from old cancellation. */
    record ConfirmReplacement(SupplierBookingReference previousBooking,
                              ConfirmBookingUseCase.Command confirmation) {}

    /** Confirmed replacement reference plus the actual inbound old cancellation. */
    record CancelPrevious(SupplierBookingReference replacementBooking,
                          CancelBookingUseCase.Command cancellation) {}
}

