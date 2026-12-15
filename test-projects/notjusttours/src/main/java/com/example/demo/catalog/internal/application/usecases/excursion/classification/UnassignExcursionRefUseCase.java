package com.example.demo.catalog.internal.application.usecases.excursion.classification;

import com.example.demo.catalog.internal.application.usecases.excursion.ExcursionUseCase;
import com.example.demo.catalog.internal.domain.excursion.Excursion;
import com.example.demo.catalog.internal.domain.excursion.ExcursionException;
import com.example.demo.catalog.internal.domain.excursion.ExcursionRepository;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.Result;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Removes a single excursionref assignment ({@code category} / {@code tag} / {@code info-item} /
 * {@code review-point} / {@code booking-field}) from an excursion. Unlike the {@code Set…} use cases this does
 * <strong>not</strong> validate the reference — removal never requires the reference to be active; it is the
 * seam used to reconcile excursions when a reference is deactivated. A system action (no ownership scope).
 */
@UseCase
public class UnassignExcursionRefUseCase extends ExcursionUseCase<UnassignExcursionRefUseCase.Command, Void> {

    public UnassignExcursionRefUseCase(ExcursionRepository repo) {
        super(repo);
    }

    /** Which kind of excursionref reference to unassign. */
    public enum RefKind {
        CATEGORY,
        TAG,
        INFO_ITEM,
        REVIEW_POINT,
        BOOKING_FIELD
    }

    public record Command(UUID excursionId, RefKind kind, UUID refId) {
    }

    @Override
    @Transactional
    public Result<Void, ExcursionException> execute(Command command) {
        return attempt(() -> {
            Excursion excursion = getById(command.excursionId());
            switch (command.kind()) {
                case CATEGORY -> excursion.unassignCategory(command.refId());
                case TAG -> excursion.unassignTag(command.refId());
                case INFO_ITEM -> excursion.unassignInfoItem(command.refId());
                case REVIEW_POINT -> excursion.unassignReviewPoint(command.refId());
                case BOOKING_FIELD -> excursion.unassignBookingField(command.refId());
            }
            save(excursion);
            return Result.success(null);
        });
    }
}
