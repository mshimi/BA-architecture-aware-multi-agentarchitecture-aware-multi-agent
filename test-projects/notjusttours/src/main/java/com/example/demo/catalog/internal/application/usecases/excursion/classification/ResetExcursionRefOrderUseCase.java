package com.example.demo.catalog.internal.application.usecases.excursion.classification;

import com.example.demo.catalog.internal.application.usecases.excursion.ExcursionUseCase;
import com.example.demo.catalog.internal.domain.excursion.Excursion;
import com.example.demo.catalog.internal.domain.excursion.ExcursionException;
import com.example.demo.catalog.internal.domain.excursion.ExcursionRepository;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.Result;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Forget an excursion's own display order for one collection — it then follows the reference lists' global order
 * again. Idempotent: resetting what was never arranged is still a success.
 */
@UseCase
public class ResetExcursionRefOrderUseCase extends ExcursionUseCase<ResetExcursionRefOrderUseCase.Command, Void> {

    public ResetExcursionRefOrderUseCase(ExcursionRepository repo) {
        super(repo);
    }

    public record Command(UUID excursionId, UUID requesterSupplierId, OrderableRef kind) {
    }

    @Override
    @Transactional
    public Result<Void, ExcursionException> execute(Command command) {
        return attempt(() -> {
            Excursion excursion = getForRequester(command.excursionId(), command.requesterSupplierId());
            switch (command.kind()) {
                case CATEGORY -> excursion.resetCategoryOrder();
                case INFO_ITEM -> excursion.resetInfoItemOrder();
                case REVIEW_POINT -> excursion.resetReviewPointOrder();
            }
            save(excursion);
            return Result.success(null);
        });
    }
}
