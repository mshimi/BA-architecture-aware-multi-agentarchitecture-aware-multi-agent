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
 * Takes a live excursion offline ({@code PUBLISHED} → {@code UNPUBLISHED}) recording a {@code reason}, driven by
 * the system rather than an admin — e.g. when the owning supplier is suspended / deactivated. The reason is
 * stored on the aggregate (shown in the read model). A no-op-safe failure ({@code InvalidPublication}) is
 * returned if the excursion is no longer published by the time this runs. Not a user action — no ownership scope.
 */
@UseCase
public class AutoUnpublishExcursionUseCase extends ExcursionUseCase<AutoUnpublishExcursionUseCase.Command, Void> {

    public AutoUnpublishExcursionUseCase(ExcursionRepository repo) {
        super(repo);
    }

    public record Command(UUID excursionId, String reason) {
    }

    @Override
    @Transactional
    public Result<Void, ExcursionException> execute(Command command) {
        return attempt(() -> {
            Excursion excursion = getById(command.excursionId());
            excursion.unpublish(command.reason());
            save(excursion);
            return Result.success(null);
        });
    }
}
