package com.example.demo.catalog.internal.application.listeners.excursion.supplier;

import com.example.demo.catalog.internal.application.usecases.excursion.publication.AutoUnpublishExcursionUseCase;
import com.example.demo.catalog.internal.domain.excursion.ExcursionRepository;
import com.example.demo.supplier.ServiceType;
import com.example.demo.supplier.SupplierEvent;
import java.util.UUID;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * Keeps the storefront consistent with the {@code supplier} module: a supplier that is no longer able to sell
 * excursions should not have live ones. When a supplier is <strong>suspended</strong>, <strong>deactivated</strong>,
 * or has the <strong>excursions service removed</strong>, this takes all of its currently-published excursions
 * offline ({@code PUBLISHED} → {@code UNPUBLISHED}), recording why on each.
 *
 * <p>An excursion is the supplier's own — the ownership cannot be removed — so the reconciliation is an unpublish,
 * not an unassign. Only published excursions are touched (drafts stay drafts); re-activating the supplier does not
 * auto-republish (that stays a manual admin action). Reacts asynchronously in its own transaction after the
 * supplier change commits.
 */
@Component
class SupplierDeactivationListener {

    private final ExcursionRepository excursions;
    private final AutoUnpublishExcursionUseCase autoUnpublish;

    SupplierDeactivationListener(ExcursionRepository excursions, AutoUnpublishExcursionUseCase autoUnpublish) {
        this.excursions = excursions;
        this.autoUnpublish = autoUnpublish;
    }

    @ApplicationModuleListener
    void on(SupplierEvent.Suspended event) {
        takeOffline(event.supplierId(), "Supplier suspended");
    }

    @ApplicationModuleListener
    void on(SupplierEvent.Deactivated event) {
        takeOffline(event.supplierId(), "Supplier deactivated");
    }

    @ApplicationModuleListener
    void on(SupplierEvent.ServiceRemoved event) {
        if (event.service() == ServiceType.EXCURSIONS) {
            takeOffline(event.supplierId(), "Supplier no longer offers excursions");
        }
    }

    private void takeOffline(UUID supplierId, String reason) {
        for (UUID excursionId : excursions.findPublishedIdsBySupplier(supplierId)) {
            autoUnpublish.execute(new AutoUnpublishExcursionUseCase.Command(excursionId, reason));
        }
    }
}
