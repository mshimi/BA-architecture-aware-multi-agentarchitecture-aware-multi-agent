package com.example.demo.catalog.internal.application.usecases.excursion.content;

import com.example.demo.catalog.internal.application.usecases.excursion.ExcursionUseCase;
import com.example.demo.catalog.internal.domain.excursion.Excursion;
import com.example.demo.catalog.internal.domain.excursion.ExcursionException;
import com.example.demo.catalog.internal.domain.excursion.ExcursionRepository;
import com.example.demo.catalog.internal.domain.excursion.content.ContentEdit;
import com.example.demo.catalog.internal.domain.excursion.content.ItineraryStep;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.Result;
import java.util.List;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/** Edits the excursion itinerary (replaces the whole ordered list of steps). Requires the content to already exist. */
@UseCase
public class EditExcursionItineraryUseCase extends ExcursionUseCase<EditExcursionItineraryUseCase.Command, Void> {

    public EditExcursionItineraryUseCase(ExcursionRepository repo) {
        super(repo);
    }

    /** @param requesterSupplierId owning supplier the caller is scoped to ({@code null} for admin — no check). */
    public record Command(UUID excursionId, UUID requesterSupplierId, List<ItineraryStep.Texts> itinerary) {
    }

    @Override
    @Transactional
    public Result<Void, ExcursionException> execute(Command command) {
        return attempt(() -> {
            Excursion excursion = getForRequester(command.excursionId(), command.requesterSupplierId());
            excursion.updateContent(ContentEdit.ofItinerary(command.itinerary()));
            save(excursion);
            return Result.success(null);
        });
    }
}
