package com.example.demo.catalog.internal.application.usecases.excursion.children;

import com.example.demo.catalog.internal.application.usecases.excursion.ExcursionUseCase;
import com.example.demo.catalog.internal.domain.excursion.Excursion;
import com.example.demo.catalog.internal.domain.excursion.ExcursionException;
import com.example.demo.catalog.internal.domain.excursion.ExcursionRepository;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.Result;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/** Removes the children policy with the given id ({@link ExcursionException.ChildrenPolicyNotFound} if absent). */
@UseCase
public class RemoveChildrenPolicyUseCase extends ExcursionUseCase<RemoveChildrenPolicyUseCase.Command, Void> {

    public RemoveChildrenPolicyUseCase(ExcursionRepository repo) {
        super(repo);
    }

    /** @param requesterSupplierId owning supplier the caller is scoped to ({@code null} for admin — no check). */
    public record Command(UUID excursionId, UUID requesterSupplierId, UUID policyId) {
    }

    @Override
    @Transactional
    public Result<Void, ExcursionException> execute(Command command) {
        return attempt(() -> {
            Excursion excursion = getForRequester(command.excursionId(), command.requesterSupplierId());
            excursion.removeChildrenPolicy(command.policyId());
            save(excursion);
            return Result.success(null);
        });
    }
}
