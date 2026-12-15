package com.example.demo.catalog.internal.web.supplier;

import com.example.demo.catalog.internal.application.usecases.excursion.publication.CheckPublishReadinessUseCase;
import com.example.demo.catalog.internal.web.ExcursionEdits;
import com.example.demo.catalog.internal.web.views.PublishReadinessResponse;
import com.example.demo.security.CurrentSupplier;
import com.example.demo.security.UserRole;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Supplier read API for an excursion's publish-readiness checklist ({@code /api/supplier/excursions/{id}};
 * ROLE_SUPPLIER). A supplier cannot drive the publication lifecycle (that is admin-only) but must see what to fix
 * on its <strong>own</strong> excursion before requesting review — scoped to {@link CurrentSupplier} (a foreign
 * excursion is a {@code 404}).
 */
@RestController
@RequestMapping("/api/supplier/excursions/{id}")
class ExcursionReadinessSupplierController {

    private final CheckPublishReadinessUseCase checkReadiness;

    ExcursionReadinessSupplierController(CheckPublishReadinessUseCase checkReadiness) {
        this.checkReadiness = checkReadiness;
    }

    /** The publish-readiness checklist for one of the caller's own excursions. */
    @GetMapping("/publish-readiness")
    PublishReadinessResponse publishReadiness(@PathVariable UUID id, @CurrentSupplier UserRole.SupplierRole supplier) {
        return PublishReadinessResponse.from(ExcursionEdits.orThrow(
                checkReadiness.execute(new CheckPublishReadinessUseCase.Command(id, supplier.supplierId()))));
    }
}
