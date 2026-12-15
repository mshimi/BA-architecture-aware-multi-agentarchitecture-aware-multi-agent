package com.example.demo.catalog.internal.application.usecases.excursion.transfer;

import com.example.demo.catalog.internal.application.ExcursionReferenceValidator;
import com.example.demo.catalog.internal.application.usecases.excursion.ExcursionUseCase;
import com.example.demo.catalog.internal.domain.excursion.Excursion;
import com.example.demo.catalog.internal.domain.excursion.ExcursionException;
import com.example.demo.catalog.internal.domain.excursion.ExcursionRepository;
import com.example.demo.catalog.internal.domain.excursion.transfer.PickupTimeWindow;
import com.example.demo.catalog.internal.domain.excursion.transfer.TransferEdit;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.Result;
import java.math.BigDecimal;
import java.util.Set;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Assigns (or replaces) the per-area transfer rule for one area — priced in the excursion's cost currency. The
 * area must exist and be active; the excursion must offer transfer (the {@link TransferEdit.AssignArea} is
 * rejected by the domain when transfer is unavailable).
 */
@UseCase
public class AssignAreaTransferUseCase extends ExcursionUseCase<AssignAreaTransferUseCase.Command, Void> {

    private final ExcursionReferenceValidator references;

    public AssignAreaTransferUseCase(ExcursionRepository repo, ExcursionReferenceValidator references) {
        super(repo);
        this.references = references;
    }

    /** @param requesterSupplierId owning supplier the caller is scoped to ({@code null} for admin — no check). */
    public record Command(
            UUID excursionId, UUID requesterSupplierId, UUID areaId, BigDecimal amount, PickupTimeWindow pickupWindow) {
    }

    @Override
    @Transactional
    public Result<Void, ExcursionException> execute(Command command) {
        return attempt(() -> {
            Excursion excursion = getForRequester(command.excursionId(), command.requesterSupplierId());
            references.validateAreas(Set.of(command.areaId()));
            excursion.updateTransfer(
                    new TransferEdit.AssignArea(command.areaId(), command.amount(), command.pickupWindow()));
            save(excursion);
            return Result.success(null);
        });
    }
}
