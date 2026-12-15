package com.example.demo.getyourguide.internal.application.usecases;

import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.AdminContext;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.Failure;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.InventoryDayView;
import com.example.demo.getyourguide.internal.domain.inventory.CapacityPolicy;
import com.example.demo.getyourguide.internal.domain.inventory.CapacityUnit;
import com.example.demo.getyourguide.internal.domain.inventory.InventoryDayId;
import com.example.demo.shared.domain.Result;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * UC-05 - Create or revise channel inventory for selected activity days.
 *
 * <p>Each day is atomic; a batch returns a separate outcome for every requested day.
 * Reject negative capacity, incompatible units and reductions below active/confirmed
 * claims. Options sharing a pool share its quantities. Buckets identify the underlying
 * resource departure rather than the advertised pickup time. Dedicated GYG allotments
 * are a proposed policy, not an implicit storefront seat claim. Pool-definition lookup
 * and validation remain a design decision before implementation.
 *
 * <p>Contract only. Implementations, validation and transaction handling are deferred.
 * See the module's docs/use-cases.md, UC-05.
 */
public interface ConfigureInventoryAllotmentUseCase {

    Result<Response, Failure> execute(Command command);

    /** One environment and a batch of independently committed day changes. */
    record Command(AdminContext context, List<DayChange> days) {}

    /** Empty expectedVersion means create-only; a value means update that version. */
    record DayChange(UUID poolId, LocalDate date, ZoneId zone, CapacityUnit unit,
                     CapacityPolicy capacity, Optional<Long> expectedVersion) {}

    /** Per-day errors preserve partial progress instead of implying batch atomicity. */
    record Response(List<DayOutcome> days) {}

    /** Result of one day change, including conflicts or capacity failures. */
    record DayOutcome(InventoryDayId day, Result<InventoryDayView, Failure> outcome) {}
}

