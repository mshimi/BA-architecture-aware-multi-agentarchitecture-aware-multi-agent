package com.example.demo.catalog.internal.web.supplier;

import com.example.demo.catalog.internal.application.usecases.excursion.children.AddChildrenPolicyUseCase;
import com.example.demo.catalog.internal.application.usecases.excursion.children.RemoveChildrenPolicyUseCase;
import com.example.demo.catalog.internal.application.usecases.excursion.children.SetChildrenPoliciesUseCase;
import com.example.demo.catalog.internal.web.ExcursionEdits;
import com.example.demo.catalog.internal.web.inputs.ChildrenPolicy;
import com.example.demo.catalog.internal.web.inputs.SetChildrenPoliciesRequest;
import com.example.demo.security.CurrentSupplier;
import com.example.demo.security.UserRole;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Supplier API for the children policies of the caller's own excursion
 * ({@code /api/supplier/excursions/{id}/children-policies}; ROLE_SUPPLIER). Foreign excursion → {@code 404}.
 */
@RestController
@RequestMapping("/api/supplier/excursions/{id}/children-policies")
class ExcursionChildrenSupplierController {

    private final AddChildrenPolicyUseCase addPolicy;
    private final RemoveChildrenPolicyUseCase removePolicy;
    private final SetChildrenPoliciesUseCase setPolicies;

    ExcursionChildrenSupplierController(
            AddChildrenPolicyUseCase addPolicy, RemoveChildrenPolicyUseCase removePolicy,
            SetChildrenPoliciesUseCase setPolicies) {
        this.addPolicy = addPolicy;
        this.removePolicy = removePolicy;
        this.setPolicies = setPolicies;
    }

    @PostMapping
    ResponseEntity<Void> add(
            @PathVariable UUID id, @Valid @RequestBody ChildrenPolicy request,
            @CurrentSupplier UserRole.SupplierRole supplier) {
        return ExcursionEdits.noContent(addPolicy.execute(new AddChildrenPolicyUseCase.Command(
                id, supplier.supplierId(), ExcursionEdits.toChildrenPolicy(request))));
    }

    @DeleteMapping("/{policyId}")
    ResponseEntity<Void> remove(
            @PathVariable UUID id, @PathVariable UUID policyId, @CurrentSupplier UserRole.SupplierRole supplier) {
        return ExcursionEdits.noContent(removePolicy.execute(
                new RemoveChildrenPolicyUseCase.Command(id, supplier.supplierId(), policyId)));
    }

    @PutMapping
    ResponseEntity<Void> replace(
            @PathVariable UUID id, @Valid @RequestBody SetChildrenPoliciesRequest request,
            @CurrentSupplier UserRole.SupplierRole supplier) {
        return ExcursionEdits.noContent(setPolicies.execute(new SetChildrenPoliciesUseCase.Command(
                id, supplier.supplierId(), ExcursionEdits.toChildrenPolicies(request.policies()))));
    }
}
