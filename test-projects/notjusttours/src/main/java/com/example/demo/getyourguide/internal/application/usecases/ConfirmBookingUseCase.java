package com.example.demo.getyourguide.internal.application.usecases;

import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.BookingView;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.Failure;
import com.example.demo.getyourguide.internal.domain.booking.PickupDetails;
import com.example.demo.getyourguide.internal.domain.booking.SuppliedRetailPrice;
import com.example.demo.getyourguide.internal.domain.booking.Traveler;
import com.example.demo.getyourguide.internal.domain.product.SupplierProductId;
import com.example.demo.getyourguide.internal.domain.product.pricing.RetailQuote;
import com.example.demo.getyourguide.internal.domain.reservation.SupplierReservationReference;
import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import com.example.demo.getyourguide.internal.domain.shared.Departure;
import com.example.demo.getyourguide.internal.domain.shared.GygReferences;
import com.example.demo.getyourguide.internal.domain.shared.ParticipantConfiguration;
import com.example.demo.shared.domain.Result;
import java.util.List;
import java.util.Optional;

/**
 * UC-14 - Convert an existing reservation into a confirmed booking with stable tickets.
 *
 * <p>Validate a retry against any existing booking before returning its original reference
 * and tickets. Otherwise verify an unexpired, unconsumed hold and all request fields
 * against its snapshot. The supplied currency/category retail prices are recorded next to the
 * frozen quote and flagged when they differ; GetYourGuide forbids failing a booking because of
 * them. Never reprice from current option configuration. Atomically create the booking,
 * consume the hold and confirm its inventory claim. Do not reapply the ordinary sales
 * cutoff to a valid hold. An amendment can share the GYG reference and have a new supplier
 * reference. No platform payment or fulfilment record is created.
 * A failed API response does not imply that GYG cancelled the customer's paid booking;
 * future implementation needs recovery/operations handling, not deferred supplier approval.
 *
 * <p>Implemented by ConfirmOptionBooking for the standard supplier endpoint. See
 * doc/BOOKING_ENDPOINT.md for retry and error semantics and remaining integration work.
 * See the module's docs/use-cases.md, UC-14.
 */
public interface ConfirmBookingUseCase {

    Result<BookingView, Failure> execute(Command command);

    /** Confirmation data is validated against the promised reservation snapshot. */
    record Command(ChannelEnvironment environment, SupplierReservationReference reservationReference,
                   SupplierProductId supplierProductId, GygReferences gygReferences,
                   Departure departure, ParticipantConfiguration participants,
                   SuppliedRetailPrice suppliedRetailPrice, List<Traveler> travelers, Optional<PickupDetails> pickup) {}
}
