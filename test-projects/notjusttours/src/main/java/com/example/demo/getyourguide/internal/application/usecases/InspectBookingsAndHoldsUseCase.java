package com.example.demo.getyourguide.internal.application.usecases;

import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.AdminContext;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.BookingView;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.Failure;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.Page;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.PageRequest;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.ReservationView;
import com.example.demo.getyourguide.internal.domain.booking.BookingState;
import com.example.demo.getyourguide.internal.domain.booking.SupplierBookingReference;
import com.example.demo.getyourguide.internal.domain.product.SupplierProductId;
import com.example.demo.getyourguide.internal.domain.reservation.ReservationState;
import com.example.demo.getyourguide.internal.domain.reservation.SupplierReservationReference;
import com.example.demo.getyourguide.internal.domain.shared.Departure;
import com.example.demo.shared.domain.Result;
import java.time.Instant;
import java.util.Optional;

/**
 * UC-17 - Read channel commitments for authorized operations users.
 *
 * <p>Provide bounded views filtered by supplier/remote references, option, occurrence,
 * state and reservation expiry. Include environment and stable source excursion mapping.
 * Booking references reused by amendments can return multiple commitments. Do not mutate
 * state, expire holds or expose traveler/pickup data outside authorized operations access.
 * An empty optional filter does not constrain that field; distinct filter fields combine.
 *
 * <p>Contract only. Implementations, validation and transaction handling are deferred.
 * See the module's docs/use-cases.md, UC-17.
 */
public interface InspectBookingsAndHoldsUseCase {

    /** Searches reservations without changing their states or claims. */
    Result<Page<ReservationView>, Failure> reservations(ReservationQuery query);

    /** Searches bookings, including separate bookings created by amendments. */
    Result<Page<BookingView>, Failure> bookings(BookingQuery query);

    /** Shared filters are scoped to the authenticated administrator's environment. */
    record Filter(Optional<SupplierProductId> supplierProductId, Optional<String> gygBookingReference,
                  Optional<Departure> departure) {}

    /** Optional expiry upper bound includes holds expiring at that instant. */
    record ReservationQuery(AdminContext context, Filter filter,
                            Optional<SupplierReservationReference> reference,
                            Optional<ReservationState> state, Optional<Instant> expiresThrough,
                            PageRequest page) {}

    /** Booking state and supplier reference further narrow the shared filters. */
    record BookingQuery(AdminContext context, Filter filter,
                        Optional<SupplierBookingReference> reference,
                        Optional<BookingState> state, PageRequest page) {}
}

