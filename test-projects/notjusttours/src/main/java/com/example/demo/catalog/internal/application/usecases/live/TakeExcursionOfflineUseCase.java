package com.example.demo.catalog.internal.application.usecases.live;

import com.example.demo.catalog.internal.domain.live.LiveExcursionException;
import com.example.demo.catalog.internal.domain.live.LiveExcursionRepository;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.Result;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Takes an excursion offline — removes its {@code live_excursions} row, so it drops out of the storefront. Driven
 * by the live listener when an excursion is unpublished. Idempotent: removing an excursion that is not live is a
 * no-op, so at-least-once event delivery is safe.
 */
@UseCase
public class TakeExcursionOfflineUseCase extends LiveExcursionUseCase<TakeExcursionOfflineUseCase.Command, Void> {

    public TakeExcursionOfflineUseCase(LiveExcursionRepository repo) {
        super(repo);
    }

    /** Take the given excursion offline. */
    public record Command(UUID excursionId) {
    }

    @Override
    @Transactional
    public Result<Void, LiveExcursionException> execute(Command command) {
        takeOffSale(command.excursionId());
        return Result.success(null);
    }
}
