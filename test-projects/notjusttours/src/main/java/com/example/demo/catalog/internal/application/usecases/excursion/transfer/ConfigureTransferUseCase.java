package com.example.demo.catalog.internal.application.usecases.excursion.transfer;

import com.example.demo.catalog.internal.application.ExcursionReferenceValidator;
import com.example.demo.catalog.internal.application.usecases.excursion.ExcursionUseCase;
import com.example.demo.catalog.internal.domain.excursion.Excursion;
import com.example.demo.catalog.internal.domain.excursion.ExcursionBuilder.AreaTransferInput;
import com.example.demo.catalog.internal.domain.excursion.ExcursionException;
import com.example.demo.catalog.internal.domain.excursion.ExcursionRepository;
import com.example.demo.catalog.internal.domain.excursion.transfer.TransferEdit;
import com.example.demo.catalog.internal.domain.excursion.transfer.TransferRequirement;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.Result;
import java.util.List;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Wholesale-replace the excursion's transfer arrangement (the {@code PUT /transfer} step): set the requirement
 * and replace all per-area rules. Every supplied area must exist and be active; {@code UNAVAILABLE} clears every
 * rule (and the domain rejects any supplied area).
 */
@UseCase
public class ConfigureTransferUseCase extends ExcursionUseCase<ConfigureTransferUseCase.Command, Void> {

    private final ExcursionReferenceValidator references;

    public ConfigureTransferUseCase(ExcursionRepository repo, ExcursionReferenceValidator references) {
        super(repo);
        this.references = references;
    }

    /** @param requesterSupplierId owning supplier the caller is scoped to ({@code null} for admin — no check). */
    public record Command(
            UUID excursionId, UUID requesterSupplierId, TransferRequirement requirement, List<AreaTransferInput> areas) {
    }

    @Override
    @Transactional
    public Result<Void, ExcursionException> execute(Command command) {
        return attempt(() -> {
            Excursion excursion = getForRequester(command.excursionId(), command.requesterSupplierId());
            references.validateAreaTransfers(command.areas());
            List<TransferEdit.AssignArea> areas = command.areas() == null ? List.of()
                    : command.areas().stream()
                            .map(a -> new TransferEdit.AssignArea(a.areaId(), a.amount(), a.pickupWindow()))
                            .toList();
            excursion.updateTransfer(new TransferEdit.Configure(command.requirement(), areas));
            save(excursion);
            return Result.success(null);
        });
    }
}
