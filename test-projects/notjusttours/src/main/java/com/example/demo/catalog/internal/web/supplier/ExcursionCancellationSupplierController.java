package com.example.demo.catalog.internal.web.supplier;

import com.example.demo.catalog.internal.application.usecases.excursion.cancellation.RemoveCancellationPolicyUseCase;
import com.example.demo.catalog.internal.application.usecases.excursion.cancellation.SetCancellationPolicyUseCase;
import com.example.demo.catalog.internal.web.ExcursionEdits;
import com.example.demo.catalog.internal.web.inputs.CancellationPolicy;
import com.example.demo.security.CurrentSupplier;
import com.example.demo.security.UserRole;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Supplier API for the cancellation policy of the caller's own excursion
 * ({@code /api/supplier/excursions/{id}/cancellation-policy}; ROLE_SUPPLIER). Foreign excursion → {@code 404}.
 */
@RestController
@RequestMapping("/api/supplier/excursions/{id}/cancellation-policy")
class ExcursionCancellationSupplierController {

    private final SetCancellationPolicyUseCase setPolicy;
    private final RemoveCancellationPolicyUseCase removePolicy;

    ExcursionCancellationSupplierController(SetCancellationPolicyUseCase setPolicy, RemoveCancellationPolicyUseCase removePolicy) {
        this.setPolicy = setPolicy;
        this.removePolicy = removePolicy;
    }

    @PutMapping
    ResponseEntity<Void> set(
            @PathVariable UUID id, @Valid @RequestBody CancellationPolicy request,
            @CurrentSupplier UserRole.SupplierRole supplier) {
        return ExcursionEdits.noContent(setPolicy.execute(new SetCancellationPolicyUseCase.Command(
                id, supplier.supplierId(), ExcursionEdits.toCancellationPolicy(request))));
    }

    @DeleteMapping
    ResponseEntity<Void> remove(@PathVariable UUID id, @CurrentSupplier UserRole.SupplierRole supplier) {
        return ExcursionEdits.noContent(removePolicy.execute(
                new RemoveCancellationPolicyUseCase.Command(id, supplier.supplierId())));
    }
}
