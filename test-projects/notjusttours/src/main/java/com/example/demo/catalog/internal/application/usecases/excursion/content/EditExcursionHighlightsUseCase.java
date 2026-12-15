package com.example.demo.catalog.internal.application.usecases.excursion.content;

import com.example.demo.catalog.internal.application.usecases.excursion.ExcursionUseCase;
import com.example.demo.catalog.internal.domain.excursion.Excursion;
import com.example.demo.catalog.internal.domain.excursion.ExcursionException;
import com.example.demo.catalog.internal.domain.excursion.ExcursionRepository;
import com.example.demo.catalog.internal.domain.excursion.content.ContentEdit;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.Result;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.List;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/** Edits the excursion highlights (replaces the whole ordered list). Requires the content to already exist. */
@UseCase
public class EditExcursionHighlightsUseCase extends ExcursionUseCase<EditExcursionHighlightsUseCase.Command, Void> {

    public EditExcursionHighlightsUseCase(ExcursionRepository repo) {
        super(repo);
    }

    /** @param requesterSupplierId owning supplier the caller is scoped to ({@code null} for admin — no check). */
    public record Command(UUID excursionId, UUID requesterSupplierId, List<Translated<String>> highlights) {
    }

    @Override
    @Transactional
    public Result<Void, ExcursionException> execute(Command command) {
        return attempt(() -> {
            Excursion excursion = getForRequester(command.excursionId(), command.requesterSupplierId());
            excursion.updateContent(ContentEdit.ofHighlights(command.highlights()));
            save(excursion);
            return Result.success(null);
        });
    }
}
