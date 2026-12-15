package com.example.demo.catalog.internal.web.admin;

import com.example.demo.catalog.internal.application.usecases.commercial.config.AdjustCommercialConfigUseCase;
import com.example.demo.catalog.internal.application.usecases.commercial.config.ResetCommercialConfigUseCase;
import com.example.demo.catalog.internal.web.CommercialsEdits;
import com.example.demo.catalog.internal.web.inputs.AdjustCommercialConfigRequest;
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
 * Admin API for an excursion's commercial resolution config
 * ({@code /api/admin/excursions/{id}/commercials/config}; ROLE_ADMIN): PUT to set/replace the price/offer
 * resolution policy, DELETE to reset it back to the defaults. Domain failures are mapped by
 * {@code CommercialsExceptionAdvice}.
 */
@RestController
@RequestMapping("/api/admin/excursions/{id}/commercials/config")
class CommercialConfigAdminController {

    private final AdjustCommercialConfigUseCase adjustConfig;
    private final ResetCommercialConfigUseCase resetConfig;

    CommercialConfigAdminController(AdjustCommercialConfigUseCase adjustConfig,
            ResetCommercialConfigUseCase resetConfig) {
        this.adjustConfig = adjustConfig;
        this.resetConfig = resetConfig;
    }

    @PutMapping
    ResponseEntity<Void> adjust(@PathVariable UUID id, @Valid @RequestBody AdjustCommercialConfigRequest request) {
        return CommercialsEdits.noContent(adjustConfig.execute(new AdjustCommercialConfigUseCase.Command(
                id, request.conflict(), request.offer(), request.referencePax(), request.rateWindowDays())));
    }

    @DeleteMapping
    ResponseEntity<Void> reset(@PathVariable UUID id) {
        return CommercialsEdits.noContent(resetConfig.execute(new ResetCommercialConfigUseCase.Command(id)));
    }
}