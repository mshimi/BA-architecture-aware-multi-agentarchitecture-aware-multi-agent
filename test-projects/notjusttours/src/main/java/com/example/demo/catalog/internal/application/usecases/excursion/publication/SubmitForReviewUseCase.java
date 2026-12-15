package com.example.demo.catalog.internal.application.usecases.excursion.publication;

import com.example.demo.catalog.internal.application.usecases.excursion.ExcursionUseCase;
import com.example.demo.catalog.internal.domain.excursion.Excursion;
import com.example.demo.catalog.internal.domain.excursion.ExcursionException;
import com.example.demo.catalog.internal.domain.excursion.ExcursionRepository;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.Result;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Submits an excursion for review ({@code DRAFT}/{@code REJECTED} → {@code PENDING}). The domain guards the
 * transition's legality ({@link ExcursionException.InvalidPublication} on an illegal move). Admin-only.
 */
@UseCase
public class SubmitForReviewUseCase extends ExcursionUseCase<SubmitForReviewUseCase.Command, Void> {

    public SubmitForReviewUseCase(ExcursionRepository repo) {
        super(repo);
    }

    public record Command(UUID excursionId) {
    }

    @Override
    @Transactional
    public Result<Void, ExcursionException> execute(Command command) {
        return attempt(() -> {
            Excursion excursion = getById(command.excursionId());
            excursion.submitForReview();
            save(excursion);
            return Result.success(null);
        });
    }
}
