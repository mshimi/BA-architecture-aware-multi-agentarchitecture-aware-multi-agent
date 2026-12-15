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
 * Takes a live excursion down ({@code PUBLISHED} → {@code UNPUBLISHED}; re-publishable), emitting the event the
 * storefront projection keys off. The domain guards the transition's legality
 * ({@link ExcursionException.InvalidPublication}). Admin-only.
 */
@UseCase
public class UnpublishExcursionUseCase extends ExcursionUseCase<UnpublishExcursionUseCase.Command, Void> {

    public UnpublishExcursionUseCase(ExcursionRepository repo) {
        super(repo);
    }

    public record Command(UUID excursionId) {
    }

    @Override
    @Transactional
    public Result<Void, ExcursionException> execute(Command command) {
        return attempt(() -> {
            Excursion excursion = getById(command.excursionId());
            excursion.unpublish();
            save(excursion);
            return Result.success(null);
        });
    }
}
