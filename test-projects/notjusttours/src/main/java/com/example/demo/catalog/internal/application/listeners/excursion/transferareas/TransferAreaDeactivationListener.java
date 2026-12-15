package com.example.demo.catalog.internal.application.listeners.excursion.transferareas;

import com.example.demo.catalog.internal.application.usecases.excursion.transfer.UnassignAreaTransferUseCase;
import com.example.demo.catalog.internal.domain.excursion.ExcursionRepository;
import com.example.demo.catalog.internal.external.GeographyGateway;
import com.example.demo.geography.GeographyEvent;
import java.util.Optional;
import java.util.UUID;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * Keeps excursion transfer policies consistent with the {@code geography} module: when an {@code Area} is
 * <strong>deactivated</strong>, this removes the per-area transfer rule for it from every excursion that still
 * offers transfer to that area.
 *
 * <p>{@link GeographyEvent.AreaStateChanged} fires on every area change (create / rename / activate / deactivate)
 * and carries no state, so the handler re-reads the area's current {@code active()} via {@link GeographyGateway}
 * and acts only when it is now inactive. For each affected excursion it removes the rule through
 * {@link UnassignAreaTransferUseCase} (which loads, unassigns and saves the aggregate — dropping the last area
 * while transfer is offered can, in turn, auto-unpublish a live excursion). Reacts asynchronously in its own
 * transaction after the area change commits.
 */
@Component
class TransferAreaDeactivationListener {

    private final GeographyGateway geography;
    private final ExcursionRepository excursions;
    private final UnassignAreaTransferUseCase unassign;

    TransferAreaDeactivationListener(
            GeographyGateway geography, ExcursionRepository excursions, UnassignAreaTransferUseCase unassign) {
        this.geography = geography;
        this.excursions = excursions;
        this.unassign = unassign;
    }

    @ApplicationModuleListener
    void on(GeographyEvent.AreaStateChanged event) {
        Optional<Boolean> active = geography.areaActive(event.areaId());
        if (active.isEmpty() || active.get()) {
            return; // still active (or no longer resolvable) — nothing to reconcile
        }
        for (UUID excursionId : excursions.findIdsWithTransferArea(event.areaId())) {
            unassign.execute(new UnassignAreaTransferUseCase.Command(excursionId, null, event.areaId()));
        }
    }
}
