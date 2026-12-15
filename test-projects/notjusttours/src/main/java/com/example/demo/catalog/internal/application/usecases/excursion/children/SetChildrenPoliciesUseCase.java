package com.example.demo.catalog.internal.application.usecases.excursion.children;

import com.example.demo.catalog.internal.application.usecases.excursion.ExcursionUseCase;
import com.example.demo.catalog.internal.domain.excursion.Excursion;
import com.example.demo.catalog.internal.domain.excursion.ExcursionException;
import com.example.demo.catalog.internal.domain.excursion.ExcursionRepository;
import com.example.demo.catalog.internal.domain.excursion.children.ChildrenPolicy;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.Result;
import java.util.List;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/** Wholesale-replaces the excursion's children policies, re-checking the one-policy-per-role rule across the new set. */
@UseCase
public class SetChildrenPoliciesUseCase extends ExcursionUseCase<SetChildrenPoliciesUseCase.Command, Void> {

    public SetChildrenPoliciesUseCase(ExcursionRepository repo) {
        super(repo);
    }

    /** @param requesterSupplierId owning supplier the caller is scoped to ({@code null} for admin — no check). */
    public record Command(UUID excursionId, UUID requesterSupplierId, List<ChildrenPolicy> policies) {
    }

    @Override
    @Transactional
    public Result<Void, ExcursionException> execute(Command command) {
        return attempt(() -> {
            Excursion excursion = getForRequester(command.excursionId(), command.requesterSupplierId());
            excursion.setChildrenPolicies(command.policies());
            save(excursion);
            return Result.success(null);
        });
    }
}
