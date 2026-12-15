package com.example.demo.getyourguide.internal.application.usecases;

import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.Failure;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.PageRequest;
import com.example.demo.getyourguide.internal.domain.reservation.ReservationState;
import com.example.demo.getyourguide.internal.domain.reservation.SupplierReservationReference;
import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import com.example.demo.shared.domain.Result;
import java.util.List;
import java.util.Optional;

/**
 * UC-18 - Expire eligible reservation holds in bounded system batches.
 *
 * <p>Use the application clock, consistent lock order and atomic reservation/claim updates.
 * Never expire a consumed hold or release its confirmed capacity. Repeated runs are safe.
 * Each hold has its own transaction and outcome; a batch may make partial progress.
 * Availability already excludes expired holds even when cleanup is delayed. Durable
 * availability work must be committed with successful changes. Continuation cursor
 * semantics must not skip due holds after retry; current time is not supplied by a client.
 *
 * <p>Contract only. Implementations, validation and transaction handling are deferred.
 * See the module's docs/use-cases.md, UC-18.
 */
public interface ExpireHoldsUseCase {

    Result<Response, Failure> execute(Command command);

    /** Trusted scheduler environment and bounded continuation request. */
    record Command(ChannelEnvironment environment, PageRequest page) {}

    /** Partial progress and a cursor for further cleanup. */
    record Response(List<HoldOutcome> holds, Optional<String> nextCursor) {}

    /** A concurrent confirmation may prevent expiry and must retain its capacity. */
    record HoldOutcome(SupplierReservationReference reference,
                       Result<ReservationState, Failure> outcome) {}
}

