package com.example.demo.catalog.internal.application.usecases.excursion.classification;

import com.example.demo.catalog.internal.application.usecases.excursion.ExcursionUseCase;
import com.example.demo.catalog.internal.domain.excursion.Excursion;
import com.example.demo.catalog.internal.domain.excursion.ExcursionException;
import com.example.demo.catalog.internal.domain.excursion.ExcursionRepository;
import com.example.demo.catalog.internal.domain.excursion.classification.InfoKind;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.Result;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Re-authors one of the excursion's custom info lines — kind and text together, validated exactly as on
 * creation. An unknown line id is {@link ExcursionException.CustomInfoItemNotFound} (404).
 */
@UseCase
public class UpdateCustomInfoItemUseCase extends ExcursionUseCase<UpdateCustomInfoItemUseCase.Command, Void> {

    public UpdateCustomInfoItemUseCase(ExcursionRepository repo) {
        super(repo);
    }

    /** @param requesterSupplierId owning supplier the caller is scoped to ({@code null} for admin — no check). */
    public record Command(UUID excursionId, UUID requesterSupplierId, UUID itemId, InfoKind kind, Translated<String> text) {
    }

    @Override
    @Transactional
    public Result<Void, ExcursionException> execute(Command command) {
        return attempt(() -> {
            Excursion excursion = getForRequester(command.excursionId(), command.requesterSupplierId());
            excursion.updateCustomInfoItem(command.itemId(), command.kind(), command.text());
            save(excursion);
            return Result.success(null);
        });
    }
}
