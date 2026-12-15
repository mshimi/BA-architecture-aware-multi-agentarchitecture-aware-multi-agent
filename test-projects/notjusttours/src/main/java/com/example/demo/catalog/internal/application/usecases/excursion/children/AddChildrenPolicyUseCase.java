package com.example.demo.catalog.internal.application.usecases.excursion.children;

import com.example.demo.catalog.internal.application.usecases.excursion.ExcursionUseCase;
import com.example.demo.catalog.internal.domain.excursion.Excursion;
import com.example.demo.catalog.internal.domain.excursion.ExcursionException;
import com.example.demo.catalog.internal.domain.excursion.ExcursionRepository;
import com.example.demo.catalog.internal.domain.excursion.children.ChildrenPolicy;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.Result;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/** Adds a children policy; rejected ({@link ExcursionException.ChildrenPolicyUsageConflict}) if its role overlaps one already assigned. */
@UseCase
public class AddChildrenPolicyUseCase extends ExcursionUseCase<AddChildrenPolicyUseCase.Command, Void> {

    public AddChildrenPolicyUseCase(ExcursionRepository repo) {
        super(repo);
    }

    /** @param requesterSupplierId owning supplier the caller is scoped to ({@code null} for admin — no check). */
    public record Command(UUID excursionId, UUID requesterSupplierId, ChildrenPolicy policy) {
    }

    @Override
    @Transactional
    public Result<Void, ExcursionException> execute(Command command) {
        return attempt(() -> {
            Excursion excursion = getForRequester(command.excursionId(), command.requesterSupplierId());
            excursion.addChildrenPolicy(command.policy());
            save(excursion);
            return Result.success(null);
        });
    }
}
