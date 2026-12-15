package com.example.demo.getyourguide.internal.application.usecases;

import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.AdminContext;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.Failure;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.ProductView;
import com.example.demo.shared.domain.Result;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * UC-07 - Record local-to-GetYourGuide activity and option references.
 *
 * <p>Validate environment-scoped uniqueness and expected product version. Verify remote
 * ownership when a supported lookup exists; otherwise report administrator-supplied
 * links as unverified. Recording links neither publishes nor reactivates anything.
 * Unknown remote option IDs must not universally block onboarding discovery requests.
 * An absent activity ID leaves its link unchanged; option entries explicitly identify
 * which links to record. Unlinking is outside this contract.
 *
 * <p>Existing references may be repeated but cannot be retargeted through this command.
 * See the module's docs/use-cases.md, UC-07.
 */
public interface RecordRemoteLinksUseCase {

    Result<Response, Failure> execute(Command command);

    /** Link changes against one owning product. */
    record Command(AdminContext context, UUID productId, long expectedVersion,
                   Optional<Long> remoteActivityId, List<OptionLinkInput> options) {}

    /** Existing local option to associate with a remote option ID. */
    record OptionLinkInput(UUID optionId, long remoteOptionId) {}

    /** Saved links with verification evidence separate from connection state. */
    record Response(ProductView product, List<LinkVerification> verification) {}

    /** Empty optionId identifies the activity link. */
    record LinkVerification(Optional<UUID> optionId, boolean remotelyVerified, String detail) {}
}

