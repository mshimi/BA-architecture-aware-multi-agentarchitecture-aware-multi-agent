package com.example.demo.getyourguide.internal.application.usecases;

import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.Failure;
import com.example.demo.getyourguide.internal.domain.booking.BookingState;
import com.example.demo.getyourguide.internal.domain.booking.SupplierBookingReference;
import com.example.demo.getyourguide.internal.domain.product.SupplierProductId;
import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import com.example.demo.getyourguide.internal.domain.shared.GygReferences;
import com.example.demo.shared.domain.Result;
import java.util.Optional;

/**
 * UC-15 - Apply an inbound booking cancellation and release its committed capacity.
 *
 * <p>Validate environment, ownership, recorded ticket redemption and the frozen departure instant.
 * Transition the booking, release inventory once and schedule applicable availability
 * work in one local transaction. Preserve distinct unknown, mismatched, already-cancelled,
 * redeemed and past-booking outcomes for adapter mapping. Never consult a newly changed
 * excursion policy. This does not issue a refund or request a supplier-initiated cancellation
 * from GetYourGuide; a local API failure must not be treated as a customer cancellation.
 *
 * <p>Implemented by CancelOptionBooking for shared and private bookings. Ownership is checked before
 * repeated cancellation is returned without writes. Any redeemed ticket blocks cancellation.
 * Timed departures at or before now return BOOKING_IN_PAST; no current price, source,
 * customer refund window or sales cutoff is consulted. The consumed reservation remains
 * consumed and issued ticket history is retained. See doc/BOOKING_CANCELLATION_ENDPOINT.md.
 * See the module's docs/use-cases.md, UC-15.
 */
public interface CancelBookingUseCase {

    Result<Response, Failure> execute(Command command);

    /** References identifying the upstream-authorized cancellation. */
    record Command(ChannelEnvironment environment, SupplierBookingReference bookingReference,
                   SupplierProductId supplierProductId, GygReferences gygReferences, Optional<String> reason) {}

    /** Before/after state lets the adapter distinguish a repeated cancellation. */
    record Response(SupplierBookingReference reference, BookingState previousState, BookingState state) {}
}

