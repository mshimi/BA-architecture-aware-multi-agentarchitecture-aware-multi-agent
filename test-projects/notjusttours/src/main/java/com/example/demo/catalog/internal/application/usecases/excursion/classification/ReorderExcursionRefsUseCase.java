package com.example.demo.catalog.internal.application.usecases.excursion.classification;

import com.example.demo.catalog.internal.application.usecases.excursion.ExcursionUseCase;
import com.example.demo.catalog.internal.domain.excursion.Excursion;
import com.example.demo.catalog.internal.domain.excursion.ExcursionException;
import com.example.demo.catalog.internal.domain.excursion.ExcursionRepository;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.Result;
import java.util.List;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Give an excursion its OWN display order for one of its assigned-reference collections (categories, the info
 * block, review points): the full list of the assigned ids in the order to print them. A permutation of what is
 * assigned — the aggregate refuses anything else ({@link ExcursionException.InvalidReorder}) — so, unlike the
 * {@code Set…} use cases, there is nothing to validate against {@code excursionref}: activeness is not the
 * concern of an arrangement. One save, one {@code @Version} bump; a concurrent edit is a 409, not a lost order.
 * Admin-scoped today (the command still carries the requester so a supplier route can inherit the ownership guard).
 */
@UseCase
public class ReorderExcursionRefsUseCase extends ExcursionUseCase<ReorderExcursionRefsUseCase.Command, Void> {

    public ReorderExcursionRefsUseCase(ExcursionRepository repo) {
        super(repo);
    }

    /** @param order the assigned ids in display order — for {@link OrderableRef#INFO_ITEM} shared and custom ids together */
    public record Command(UUID excursionId, UUID requesterSupplierId, OrderableRef kind, List<UUID> order) {
    }

    @Override
    @Transactional
    public Result<Void, ExcursionException> execute(Command command) {
        return attempt(() -> {
            Excursion excursion = getForRequester(command.excursionId(), command.requesterSupplierId());
            switch (command.kind()) {
                case CATEGORY -> excursion.reorderCategories(command.order());
                case INFO_ITEM -> excursion.reorderInfoItems(command.order());
                case REVIEW_POINT -> excursion.reorderReviewPoints(command.order());
            }
            save(excursion);
            return Result.success(null);
        });
    }
}
