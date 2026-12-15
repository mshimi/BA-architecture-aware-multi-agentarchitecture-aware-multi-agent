package com.example.demo.catalog.internal.application.usecases.excursion.classification;

import com.example.demo.catalog.internal.application.ExcursionReferenceValidator;
import com.example.demo.catalog.internal.application.usecases.excursion.ExcursionUseCase;
import com.example.demo.catalog.internal.domain.excursion.Excursion;
import com.example.demo.catalog.internal.domain.excursion.ExcursionException;
import com.example.demo.catalog.internal.domain.excursion.ExcursionRepository;
import com.example.demo.catalog.internal.domain.excursion.classification.ClassificationEdit;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.Result;
import java.util.Set;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/** Sets (replaces) the excursion's assigned review-points; each must exist and be active. */
@UseCase
public class SetReviewPointsUseCase extends ExcursionUseCase<SetReviewPointsUseCase.Command, Void> {

    private final ExcursionReferenceValidator references;

    public SetReviewPointsUseCase(ExcursionRepository repo, ExcursionReferenceValidator references) {
        super(repo);
        this.references = references;
    }

    /** @param requesterSupplierId owning supplier the caller is scoped to ({@code null} for admin — no check). */
    public record Command(UUID excursionId, UUID requesterSupplierId, Set<UUID> reviewPoints) {
    }

    @Override
    @Transactional
    public Result<Void, ExcursionException> execute(Command command) {
        return attempt(() -> {
            Excursion excursion = getForRequester(command.excursionId(), command.requesterSupplierId());
            references.validateReviewPoints(command.reviewPoints());
            excursion.updateClassification(new ClassificationEdit(null, null, null, command.reviewPoints(), null, null));
            save(excursion);
            return Result.success(null);
        });
    }
}
