package com.example.demo.getyourguide.internal.application.usecases;

import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.Failure;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.OccurrenceView;
import com.example.demo.getyourguide.internal.domain.product.SupplierProductId;
import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import com.example.demo.shared.domain.Result;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * UC-11 - Read dated availability and complete retail prices for an option.
 *
 * <p>Resolve source departures and schedule restrictions, evaluate eligibility/priceability,
 * and read remaining channel capacity including unexpired claims. Return every selected
 * starting time independently under the same supplier product ID, preserving time-zone
 * offsets and shared-pool semantics. Do not allocate inventory. Source/price failures
 * must stay distinguishable from genuine sellouts. The adapter maps unavailable/unknown
 * products and vacancy strategy to the protocol; category capacities are not additive.
 *
 * <p>Implemented by QueryOptionAvailability using saved dated prices and GYG inventory.
 * See the module's docs/use-cases.md, UC-11.
 */
public interface QueryAvailabilityUseCase {

    Result<Response, Failure> execute(Query query);

    /** Inclusive offset-bearing interval; reject reversed ranges. */
    record Query(ChannelEnvironment environment, SupplierProductId supplierProductId,
                 OffsetDateTime fromInclusive, OffsetDateTime toInclusive) {}

    /** Each occurrence has its own cutoff, retail prices and capacity information. */
    record Response(SupplierProductId supplierProductId, List<OccurrenceView> occurrences) {}
}

