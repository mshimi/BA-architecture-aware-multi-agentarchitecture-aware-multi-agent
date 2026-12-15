package com.example.demo.getyourguide.internal.application.usecases;

import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.Failure;
import com.example.demo.getyourguide.internal.domain.product.SupplierProductId;
import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import com.example.demo.getyourguide.internal.domain.shared.DateRange;
import com.example.demo.shared.domain.Result;
import java.util.List;

/**
 * UC-21 - Reconcile eligibility and arrange durable availability notifications.
 *
 * <p>Re-evaluate occurrences after source/configuration changes and time-based cutoffs.
 * Use bounded polling until a supported source feed exists. Coalesce and retry durable
 * outbound work according to the protocol, committing scheduling with relevant local
 * changes. Deliver outside inventory locks. Upstream outages must stay operational
 * failures, never fabricated zero-stock updates. Scheduled delivery is not delivered
 * availability. Notification transport/retry state belongs outside domain aggregates.
 *
 * <p>Contract only. Implementations, validation and transaction handling are deferred.
 * See the module's docs/use-cases.md, UC-21.
 */
public interface RefreshEligibilityAndAvailabilityUseCase {

    /** Refreshes affected dates and records pending outbound work. */
    Result<RefreshResponse, Failure> refresh(RefreshCommand command);

    /** Delivers a bounded batch of due notifications, including retries. */
    Result<DeliveryResponse, Failure> deliverPending(DeliveryCommand command);

    /** Each supplied option is reconciled only within the selected date window. */
    record RefreshCommand(ChannelEnvironment environment, List<SupplierProductId> supplierProductIds,
                          DateRange dates) {}

    /** Per-option results expose partial source failures without zeroing inventory. */
    record RefreshResponse(List<RefreshOutcome> options) {}

    /** Number of notifications durably scheduled, not remotely acknowledged. */
    record RefreshOutcome(SupplierProductId supplierProductId, Result<Integer, Failure> queuedNotifications) {}

    /** A trusted worker bounds how much pending work it attempts. */
    record DeliveryCommand(ChannelEnvironment environment, int limit) {}

    /** Counters distinguish acknowledgments, retry work and permanent failures. */
    record DeliveryResponse(int delivered, int retryScheduled, int permanentlyFailed) {}
}

