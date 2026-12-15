package com.example.demo.catalog.internal.application.usecases.excursion.attributes;

import com.example.demo.catalog.internal.application.usecases.excursion.ExcursionUseCase;
import com.example.demo.catalog.internal.domain.excursion.Excursion;
import com.example.demo.catalog.internal.domain.excursion.ExcursionException;
import com.example.demo.catalog.internal.domain.excursion.ExcursionRepository;
import com.example.demo.catalog.internal.domain.excursion.confirmation.ConfirmationMode;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.Result;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * ON-REQUEST feature: sets how bookings of the excursion are confirmed — pay at checkout
 * ({@code INSTANT}) or pay only after the supplier confirmed ({@code ON_REQUEST}). Items already
 * in carts keep the mode they were frozen with.
 */
@UseCase
public class SetConfirmationModeUseCase extends ExcursionUseCase<SetConfirmationModeUseCase.Command, Void> {

    public SetConfirmationModeUseCase(ExcursionRepository repo) {
        super(repo);
    }

    /** @param requesterSupplierId owning supplier the caller is scoped to ({@code null} for admin — no check). */
    public record Command(UUID excursionId, UUID requesterSupplierId, ConfirmationMode mode) {
    }

    @Override
    @Transactional
    public Result<Void, ExcursionException> execute(Command command) {
        return attempt(() -> {
            Excursion excursion = getForRequester(command.excursionId(), command.requesterSupplierId());
            excursion.setConfirmationMode(command.mode());
            save(excursion);
            return Result.success(null);
        });
    }
}
