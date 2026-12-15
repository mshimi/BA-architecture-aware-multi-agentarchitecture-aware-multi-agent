package com.example.demo.catalog.internal.application.listeners.excursion.referance;

import com.example.demo.catalog.internal.application.usecases.excursion.classification.UnassignExcursionRefUseCase;
import com.example.demo.catalog.internal.application.usecases.excursion.classification.UnassignExcursionRefUseCase.RefKind;
import com.example.demo.catalog.internal.domain.excursion.ExcursionRepository;
import com.example.demo.catalog.internal.external.ExcursionRefGateway;
import com.example.demo.excursionref.ExcursionRefEvent;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * Keeps excursion classifications consistent with the {@code excursionref} module: when a reference
 * (category / tag / info-item / review-point / booking-field) is <strong>deactivated</strong>, this strips it
 * from every excursion that still references it.
 *
 * <p>The {@code …StateChanged} events fire on <em>every</em> change (create / rename / activate / deactivate) and
 * carry no state, so each handler re-reads the reference's current {@code active()} via {@link ExcursionRefGateway}
 * and acts only when it is now inactive (a rename or re-activation is a no-op). For each affected excursion it
 * removes the reference through {@link UnassignExcursionRefUseCase} (which loads, unassigns and saves the
 * aggregate — dropping the last category can, in turn, auto-unpublish a live excursion). Reacts asynchronously in
 * its own transaction after the reference change commits.
 *
 * <p><strong>Subscribed per variant, not to the sealed family (B4):</strong> a listener on the whole
 * {@code ExcursionRefEvent} interface wrote an {@code event_publication} row for every one of its ten
 * variants — including the five {@code …ContentChanged} events the old {@code default -> {}} branch
 * dropped. Those now never reach this module's registry at all.
 */
@Component
class ExcursionRefDeactivationListener {

    private final ExcursionRefGateway references;
    private final ExcursionRepository excursions;
    private final UnassignExcursionRefUseCase unassign;

    ExcursionRefDeactivationListener(
            ExcursionRefGateway references, ExcursionRepository excursions, UnassignExcursionRefUseCase unassign) {
        this.references = references;
        this.excursions = excursions;
        this.unassign = unassign;
    }

    @ApplicationModuleListener
    void on(ExcursionRefEvent.CategoryStateChanged event) {
        reconcile(RefKind.CATEGORY, event.categoryId(), references.categoryActive(event.categoryId()),
                () -> excursions.findIdsWithCategory(event.categoryId()));
    }

    @ApplicationModuleListener
    void on(ExcursionRefEvent.TagStateChanged event) {
        reconcile(RefKind.TAG, event.tagId(), references.tagActive(event.tagId()),
                () -> excursions.findIdsWithTag(event.tagId()));
    }

    @ApplicationModuleListener
    void on(ExcursionRefEvent.InfoItemStateChanged event) {
        reconcile(RefKind.INFO_ITEM, event.infoItemId(), references.infoItemActive(event.infoItemId()),
                () -> excursions.findIdsWithInfoItem(event.infoItemId()));
    }

    @ApplicationModuleListener
    void on(ExcursionRefEvent.ReviewPointStateChanged event) {
        reconcile(RefKind.REVIEW_POINT, event.reviewPointId(),
                references.reviewPointActive(event.reviewPointId()),
                () -> excursions.findIdsWithReviewPoint(event.reviewPointId()));
    }

    @ApplicationModuleListener
    void on(ExcursionRefEvent.BookingFieldStateChanged event) {
        reconcile(RefKind.BOOKING_FIELD, event.bookingFieldId(),
                references.bookingFieldActive(event.bookingFieldId()),
                () -> excursions.findIdsWithBookingField(event.bookingFieldId()));
    }

    /**
     * Strip {@code refId} from every excursion that references it, but only when the reference is now inactive.
     * A reference that no longer resolves ({@code active} empty) or is still active is left untouched — and the
     * (jsonb) lookup of affected excursions is deferred behind {@code affected} so it runs only then.
     */
    private void reconcile(RefKind kind, UUID refId, Optional<Boolean> active, Supplier<List<UUID>> affected) {
        if (active.isEmpty() || active.get()) {
            return; // still active (or no longer resolvable) — nothing to reconcile
        }
        for (UUID excursionId : affected.get()) {
            unassign.execute(new UnassignExcursionRefUseCase.Command(excursionId, kind, refId));
        }
    }
}
