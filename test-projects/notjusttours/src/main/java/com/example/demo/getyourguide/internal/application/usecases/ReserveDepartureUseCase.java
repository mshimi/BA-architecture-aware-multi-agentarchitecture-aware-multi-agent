package com.example.demo.getyourguide.internal.application.usecases;

import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.Failure;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.ReservationView;
import com.example.demo.getyourguide.internal.domain.product.SupplierProductId;
import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import com.example.demo.getyourguide.internal.domain.shared.Departure;
import com.example.demo.getyourguide.internal.domain.shared.GygReferences;
import com.example.demo.getyourguide.internal.domain.shared.ParticipantConfiguration;
import com.example.demo.shared.domain.Result;

/**
 * UC-12 - Hold capacity for one exact option occurrence and party.
 *
 * <p>Validate references, categories, eligibility, cutoff, price and the selected start.
 * Atomically recheck configuration and capacity, claim inventory and persist reservation
 * with frozen option/occurrence/price terms. Resolve supplier uncertainty before accepting
 * the hold; this is not a manual on-request approval flow. Failures must leave no orphan
 * claim. A committing lock order and expiry handling are required in implementation.
 * Supported retries must not create another hold; a GYG booking reference alone is not
 * an idempotency key because amendments reuse it. Retry fingerprint rules and hold
 * duration are implemented as documented in doc/RESERVATION_ENDPOINT.md (60-minute hold).
 *
 * <p>Implemented by ReserveOptionDeparture for the standard supplier endpoint. Active retries
 * replay their frozen promise; expired/released attempts may be reserved again.
 * See the module's docs/use-cases.md, UC-12.
 */
public interface ReserveDepartureUseCase {

    Result<ReservationView, Failure> execute(Command command);

    /** Exact advertised departure, party and upstream references; no client-selected expiry. */
    record Command(ChannelEnvironment environment, SupplierProductId supplierProductId,
                   Departure departure, ParticipantConfiguration participants, GygReferences gygReferences) {}
}

