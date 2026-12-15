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
 * Rejects a submitted excursion ({@code PENDING} → {@code REJECTED}) with a note explaining why (required by the
 * {@code Publication} VO). The domain guards the transition's legality
 * ({@link ExcursionException.InvalidPublication}). Admin-only.
 */
@UseCase
public class RejectExcursionUseCase extends ExcursionUseCase<RejectExcursionUseCase.Command, Void> {

    public RejectExcursionUseCase(ExcursionRepository repo) {
        super(repo);
    }

    public record Command(UUID excursionId, String note) {
    }

    @Override
    @Transactional
    public Result<Void, ExcursionException> execute(Command command) {
        return attempt(() -> {
            Excursion excursion = getById(command.excursionId());
            excursion.reject(command.note());
            save(excursion);
            return Result.success(null);
        });
    }
}
