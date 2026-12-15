package com.example.demo.catalog.internal.application.usecases.excursion.attributes;

import com.example.demo.catalog.internal.application.usecases.excursion.ExcursionUseCase;
import com.example.demo.catalog.internal.domain.excursion.ChildAdmission;
import com.example.demo.catalog.internal.domain.excursion.Excursion;
import com.example.demo.catalog.internal.domain.excursion.ExcursionException;
import com.example.demo.catalog.internal.domain.excursion.ExcursionRepository;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.Result;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/** Sets the excursion's child-admission policy (whether children are allowed + the minimum age). */
@UseCase
public class SetChildAdmissionUseCase extends ExcursionUseCase<SetChildAdmissionUseCase.Command, Void> {

    public SetChildAdmissionUseCase(ExcursionRepository repo) {
        super(repo);
    }

    /** @param requesterSupplierId owning supplier the caller is scoped to ({@code null} for admin — no check). */
    public record Command(UUID excursionId, UUID requesterSupplierId, ChildAdmission childAdmission) {
    }

    @Override
    @Transactional
    public Result<Void, ExcursionException> execute(Command command) {
        return attempt(() -> {
            Excursion excursion = getForRequester(command.excursionId(), command.requesterSupplierId());
            excursion.setChildAdmission(command.childAdmission());
            save(excursion);
            return Result.success(null);
        });
    }
}
