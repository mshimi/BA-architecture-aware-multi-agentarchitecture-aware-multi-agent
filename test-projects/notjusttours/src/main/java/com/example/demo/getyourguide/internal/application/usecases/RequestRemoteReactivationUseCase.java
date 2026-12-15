package com.example.demo.getyourguide.internal.application.usecases;

import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.AdminContext;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.Failure;
import com.example.demo.shared.domain.Result;
import java.util.UUID;

/**
 * UC-20 - Request remote reactivation after local readiness checks.
 *
 * <p>Validate local readiness and connection identity, then invoke the supported outbound
 * operation outside inventory locks. Persist the actual outcome; local enablement or a
 * successful dispatch alone is not proof of remote activation. Timeouts remain uncertain
 * and need reconciliation. Use durable request identity for safe retries and do not
 * overwrite a newer deactivation with a stale response.
 *
 * <p>Contract only. Implementations, validation and transaction handling are deferred.
 * See the module's docs/use-cases.md, UC-20.
 */
public interface RequestRemoteReactivationUseCase {

    Result<Response, Failure> execute(Command command);

    /** Audited request for one option at the administrator's observed product version. */
    record Command(AdminContext context, UUID productId, UUID optionId, long expectedVersion) {}

    /** PENDING/UNKNOWN distinguish queued work or timeout from confirmed activation. */
    record Response(UUID operationId, ReactivationOutcome outcome, String detail) {}

    /** Actual remote result, including uncertainty rather than invented success. */
    enum ReactivationOutcome { PENDING, CONFIRMED, REJECTED, UNKNOWN }
}

