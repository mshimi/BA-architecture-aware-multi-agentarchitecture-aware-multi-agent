package com.example.demo.getyourguide.internal.application.usecases;

import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.AdminContext;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.Failure;
import com.example.demo.getyourguide.internal.domain.booking.SupplierBookingReference;
import com.example.demo.getyourguide.internal.domain.booking.Ticket;
import com.example.demo.shared.domain.Result;
import java.time.Instant;

/**
 * UC-22 - Record ticket redemption once for a confirmed channel booking.
 *
 * <p>This optional later-phase operation validates booking ownership, expected version,
 * ticket identity and compatible booking state. Persist redemption once and atomically
 * schedule GYG notification if configured. Outbound retry must not redeem the ticket
 * again or change its original redemption time. A duplicate with matching facts returns
 * the original ticket; conflicting repeats fail. Actual delivery belongs to outbound
 * application/infrastructure work, not the booking aggregate.
 *
 * <p>Contract only. Implementations, validation and transaction handling are deferred.
 * See the module's docs/use-cases.md, UC-22.
 */
public interface RecordTicketRedemptionUseCase {

    Result<Ticket, Failure> execute(Command command);

    /** The redeemedAt value is the observed event time; audit uses the application clock. */
    record Command(AdminContext context, SupplierBookingReference bookingReference,
                   long expectedVersion, String ticketCode, Instant redeemedAt) {}
}

