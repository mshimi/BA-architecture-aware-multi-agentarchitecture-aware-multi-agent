package com.example.demo.getyourguide.internal.application.usecases;

import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.EligibilityReport;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.Failure;
import com.example.demo.getyourguide.internal.domain.product.SupplierProductId;
import com.example.demo.getyourguide.internal.domain.product.connection.RemoteConnectionState;
import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import com.example.demo.shared.domain.Result;
import java.util.Optional;

/**
 * UC-19 - Record a remote option deactivation and stop new sales.
 *
 * <p>Resolve and cross-check supplied references in the authenticated environment.
 * Record the remote reason and deactivation independently from local desired state.
 * Preserve all existing holds, bookings and cancellation/confirmation addressing.
 * Duplicate notifications are harmless. Do not deactivate unrelated siblings or infer
 * that the whole remote activity was deactivated from an option notification.
 *
 * <p>Contract only. Implementations, validation and transaction handling are deferred.
 * See the module's docs/use-cases.md, UC-19.
 */
public interface HandleRemoteDeactivationUseCase {

    Result<Response, Failure> execute(Command command);

    /** Remote IDs are optional when the supported notification supplies only supplier identity. */
    record Command(ChannelEnvironment environment, SupplierProductId supplierProductId,
                   Optional<Long> remoteActivityId, Optional<Long> remoteOptionId, String reason) {}

    /** Updated remote state and effective new-sales eligibility. */
    record Response(SupplierProductId supplierProductId, RemoteConnectionState connectionState,
                    EligibilityReport eligibility) {}
}

