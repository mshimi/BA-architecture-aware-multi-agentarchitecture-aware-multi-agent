package com.example.demo.catalog.internal.application.usecases.excursion.transfer;

import com.example.demo.catalog.internal.application.usecases.excursion.ExcursionUseCase;
import com.example.demo.catalog.internal.domain.excursion.Excursion;
import com.example.demo.catalog.internal.domain.excursion.ExcursionException;
import com.example.demo.catalog.internal.domain.excursion.ExcursionRepository;
import com.example.demo.catalog.internal.domain.excursion.transfer.TransferEdit;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.Result;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/** Removes the per-area transfer rule for one area. No reference validation — removing a rule references nothing. */
@UseCase
public class UnassignAreaTransferUseCase extends ExcursionUseCase<UnassignAreaTransferUseCase.Command, Void> {

    public UnassignAreaTransferUseCase(ExcursionRepository repo) {
        super(repo);
    }

    /** @param requesterSupplierId owning supplier the caller is scoped to ({@code null} for admin — no check). */
    public record Command(UUID excursionId, UUID requesterSupplierId, UUID areaId) {
    }

    @Override
    @Transactional
    public Result<Void, ExcursionException> execute(Command command) {
        return attempt(() -> {
            Excursion excursion = getForRequester(command.excursionId(), command.requesterSupplierId());
            excursion.updateTransfer(new TransferEdit.UnassignArea(command.areaId()));
            save(excursion);
            return Result.success(null);
        });
    }
}
