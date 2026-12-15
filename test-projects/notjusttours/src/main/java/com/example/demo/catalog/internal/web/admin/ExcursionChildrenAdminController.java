package com.example.demo.catalog.internal.web.admin;

import com.example.demo.catalog.internal.application.usecases.excursion.children.AddChildrenPolicyUseCase;
import com.example.demo.catalog.internal.application.usecases.excursion.children.RemoveChildrenPolicyUseCase;
import com.example.demo.catalog.internal.application.usecases.excursion.children.SetChildrenPoliciesUseCase;
import com.example.demo.catalog.internal.web.ExcursionEdits;
import com.example.demo.catalog.internal.web.inputs.ChildrenPolicy;
import com.example.demo.catalog.internal.web.inputs.SetChildrenPoliciesRequest;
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
 * Admin API for an excursion's children policies ({@code /api/admin/excursions/{id}/children-policies};
 * ROLE_ADMIN): POST to add one (rejected on role overlap), DELETE {policyId} to remove, PUT to replace all.
 */
@RestController
@RequestMapping("/api/admin/excursions/{id}/children-policies")
class ExcursionChildrenAdminController {

    private final AddChildrenPolicyUseCase addPolicy;
    private final RemoveChildrenPolicyUseCase removePolicy;
    private final SetChildrenPoliciesUseCase setPolicies;

    ExcursionChildrenAdminController(
            AddChildrenPolicyUseCase addPolicy, RemoveChildrenPolicyUseCase removePolicy,
            SetChildrenPoliciesUseCase setPolicies) {
        this.addPolicy = addPolicy;
        this.removePolicy = removePolicy;
        this.setPolicies = setPolicies;
    }

    @PostMapping
    ResponseEntity<Void> add(@PathVariable UUID id, @Valid @RequestBody ChildrenPolicy request) {
        return ExcursionEdits.noContent(addPolicy.execute(new AddChildrenPolicyUseCase.Command(
                id, null, ExcursionEdits.toChildrenPolicy(request))));
    }

    @DeleteMapping("/{policyId}")
    ResponseEntity<Void> remove(@PathVariable UUID id, @PathVariable UUID policyId) {
        return ExcursionEdits.noContent(removePolicy.execute(new RemoveChildrenPolicyUseCase.Command(id, null, policyId)));
    }

    @PutMapping
    ResponseEntity<Void> replace(@PathVariable UUID id, @Valid @RequestBody SetChildrenPoliciesRequest request) {
        return ExcursionEdits.noContent(setPolicies.execute(new SetChildrenPoliciesUseCase.Command(
                id, null, ExcursionEdits.toChildrenPolicies(request.policies()))));
    }
}
