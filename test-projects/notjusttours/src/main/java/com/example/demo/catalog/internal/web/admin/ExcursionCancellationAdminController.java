package com.example.demo.catalog.internal.web.admin;

import com.example.demo.catalog.internal.application.usecases.excursion.cancellation.RemoveCancellationPolicyUseCase;
import com.example.demo.catalog.internal.application.usecases.excursion.cancellation.SetCancellationPolicyUseCase;
import com.example.demo.catalog.internal.web.ExcursionEdits;
import com.example.demo.catalog.internal.web.inputs.CancellationPolicy;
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
 * Admin API for the excursion cancellation policy ({@code /api/admin/excursions/{id}/cancellation-policy};
 * ROLE_ADMIN): PUT to set/replace, DELETE to remove.
 */
@RestController
@RequestMapping("/api/admin/excursions/{id}/cancellation-policy")
class ExcursionCancellationAdminController {

    private final SetCancellationPolicyUseCase setPolicy;
    private final RemoveCancellationPolicyUseCase removePolicy;

    ExcursionCancellationAdminController(SetCancellationPolicyUseCase setPolicy, RemoveCancellationPolicyUseCase removePolicy) {
        this.setPolicy = setPolicy;
        this.removePolicy = removePolicy;
    }

    @PutMapping
    ResponseEntity<Void> set(@PathVariable UUID id, @Valid @RequestBody CancellationPolicy request) {
        return ExcursionEdits.noContent(setPolicy.execute(new SetCancellationPolicyUseCase.Command(
                id, null, ExcursionEdits.toCancellationPolicy(request))));
    }

    @DeleteMapping
    ResponseEntity<Void> remove(@PathVariable UUID id) {
        return ExcursionEdits.noContent(removePolicy.execute(new RemoveCancellationPolicyUseCase.Command(id, null)));
    }
}
