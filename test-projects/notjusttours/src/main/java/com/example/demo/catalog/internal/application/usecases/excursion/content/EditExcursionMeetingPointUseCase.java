package com.example.demo.catalog.internal.application.usecases.excursion.content;

import com.example.demo.catalog.internal.application.usecases.excursion.ExcursionUseCase;
import com.example.demo.catalog.internal.domain.excursion.Excursion;
import com.example.demo.catalog.internal.domain.excursion.ExcursionException;
import com.example.demo.catalog.internal.domain.excursion.ExcursionRepository;
import com.example.demo.catalog.internal.domain.excursion.content.ContentEdit;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.Result;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/** Edits the excursion meeting point — per-language description plus a plain address. Requires existing content. */
@UseCase
public class EditExcursionMeetingPointUseCase
        extends ExcursionUseCase<EditExcursionMeetingPointUseCase.Command, Void> {

    public EditExcursionMeetingPointUseCase(ExcursionRepository repo) {
        super(repo);
    }

    /** @param requesterSupplierId owning supplier the caller is scoped to ({@code null} for admin — no check). */
    public record Command(UUID excursionId, UUID requesterSupplierId, Translated<String> description, String address) {
    }

    @Override
    @Transactional
    public Result<Void, ExcursionException> execute(Command command) {
        return attempt(() -> {
            Excursion excursion = getForRequester(command.excursionId(), command.requesterSupplierId());
            excursion.updateContent(ContentEdit.ofMeetingPoint(command.description(), command.address()));
            save(excursion);
            return Result.success(null);
        });
    }
}
