package com.example.demo.catalog.internal.application.usecases.excursion.cancellation;

import com.example.demo.catalog.internal.application.usecases.excursion.ExcursionUseCase;
import com.example.demo.catalog.internal.domain.excursion.Excursion;
import com.example.demo.catalog.internal.domain.excursion.ExcursionException;
import com.example.demo.catalog.internal.domain.excursion.ExcursionRepository;
import com.example.demo.catalog.internal.domain.excursion.cancellation.CancellationPolicy;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.Result;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/** Sets (or replaces) the excursion's cancellation policy. */
@UseCase
public class SetCancellationPolicyUseCase extends ExcursionUseCase<SetCancellationPolicyUseCase.Command, Void> {

    public SetCancellationPolicyUseCase(ExcursionRepository repo) {
        super(repo);
    }

    /** @param requesterSupplierId owning supplier the caller is scoped to ({@code null} for admin — no check). */
    public record Command(UUID excursionId, UUID requesterSupplierId, CancellationPolicy policy) {
    }

    @Override
    @Transactional
    public Result<Void, ExcursionException> execute(Command command) {
        return attempt(() -> {
            Excursion excursion = getForRequester(command.excursionId(), command.requesterSupplierId());
            excursion.setCancellationPolicy(command.policy());
            save(excursion);
            return Result.success(null);
        });
    }
}
