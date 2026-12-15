package com.example.demo.catalog.internal.application.usecases.excursion.transfer;

import com.example.demo.catalog.internal.application.usecases.excursion.ExcursionUseCase;
import com.example.demo.catalog.internal.domain.excursion.Excursion;
import com.example.demo.catalog.internal.domain.excursion.ExcursionException;
import com.example.demo.catalog.internal.domain.excursion.ExcursionRepository;
import com.example.demo.catalog.internal.domain.excursion.transfer.TransferEdit;
import com.example.demo.catalog.internal.domain.excursion.transfer.TransferRequirement;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.Result;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Sets the excursion's overall transfer requirement — {@code REQUIRED} / {@code OPTIONAL} / {@code UNAVAILABLE}
 * (the latter withdraws transfer and unassigns every area rule). No reference validation.
 */
@UseCase
public class SetTransferRequirementUseCase extends ExcursionUseCase<SetTransferRequirementUseCase.Command, Void> {

    public SetTransferRequirementUseCase(ExcursionRepository repo) {
        super(repo);
    }

    /** @param requesterSupplierId owning supplier the caller is scoped to ({@code null} for admin — no check). */
    public record Command(UUID excursionId, UUID requesterSupplierId, TransferRequirement requirement) {
    }

    @Override
    @Transactional
    public Result<Void, ExcursionException> execute(Command command) {
        return attempt(() -> {
            Excursion excursion = getForRequester(command.excursionId(), command.requesterSupplierId());
            excursion.updateTransfer(toEdit(command.requirement()));
            save(excursion);
            return Result.success(null);
        });
    }

    private static TransferEdit toEdit(TransferRequirement requirement) {
        return switch (requirement) {
            case REQUIRED -> new TransferEdit.RequireTransfer();
            case OPTIONAL -> new TransferEdit.AllowOptionalTransfer();
            case UNAVAILABLE -> new TransferEdit.WithdrawTransfer();
        };
    }
}
