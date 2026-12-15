package com.example.demo.catalog.internal.application.usecases.excursion.attributes;

import com.example.demo.catalog.internal.application.ExcursionReferenceValidator;
import com.example.demo.catalog.internal.application.usecases.excursion.ExcursionUseCase;
import com.example.demo.catalog.internal.domain.excursion.Excursion;
import com.example.demo.catalog.internal.domain.excursion.ExcursionException;
import com.example.demo.catalog.internal.domain.excursion.ExcursionRepository;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.Result;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/** Sets (or clears, with {@code null}) the excursion's owning city; a non-null city must exist and be active. */
@UseCase
public class SetCityUseCase extends ExcursionUseCase<SetCityUseCase.Command, Void> {

    private final ExcursionReferenceValidator references;

    public SetCityUseCase(ExcursionRepository repo, ExcursionReferenceValidator references) {
        super(repo);
        this.references = references;
    }

    /** @param requesterSupplierId owning supplier the caller is scoped to ({@code null} for admin — no check). */
    public record Command(UUID excursionId, UUID requesterSupplierId, UUID cityId) {
    }

    @Override
    @Transactional
    public Result<Void, ExcursionException> execute(Command command) {
        return attempt(() -> {
            Excursion excursion = getForRequester(command.excursionId(), command.requesterSupplierId());
            references.validateCity(command.cityId());
            excursion.setCity(command.cityId());
            save(excursion);
            return Result.success(null);
        });
    }
}
