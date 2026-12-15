package com.example.demo.transfers.internal.web.admin;

import com.example.demo.transfers.internal.application.usecases.config.ActivateConfigurationUseCase;
import com.example.demo.transfers.internal.application.usecases.config.DeactivateConfigurationUseCase;
import com.example.demo.transfers.internal.application.usecases.config.ResetConfigurationUseCase;
import com.example.demo.transfers.internal.application.usecases.config.UpdateConfigurationUseCase;
import com.example.demo.transfers.internal.application.usecases.create.CreateSupplierTransferUseCase;
import com.example.demo.transfers.internal.web.TransfersEdits;
import com.example.demo.transfers.internal.web.admin.inputs.AdminTransferInputs;
import com.example.demo.transfers.internal.web.admin.inputs.AdminTransferInputs.TransferConfigRequest;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Admin API for a supplier's transfer itself ({@code /api/admin/transfers/{supplierId}}; ROLE_ADMIN): create the
 * transfer, and manage its configuration (update the booking rules, reset to defaults, activate / deactivate).
 * Its vehicles and trips are managed by the sibling {@code .../vehicles} and {@code .../trips} controllers.
 */
@RestController
@RequestMapping("/api/admin/transfers/{supplierId}")
class TransferAdminController {

    private final CreateSupplierTransferUseCase create;
    private final UpdateConfigurationUseCase updateConfig;
    private final ResetConfigurationUseCase resetConfig;
    private final ActivateConfigurationUseCase activateConfig;
    private final DeactivateConfigurationUseCase deactivateConfig;

    TransferAdminController(
            CreateSupplierTransferUseCase create, UpdateConfigurationUseCase updateConfig,
            ResetConfigurationUseCase resetConfig, ActivateConfigurationUseCase activateConfig,
            DeactivateConfigurationUseCase deactivateConfig) {
        this.create = create;
        this.updateConfig = updateConfig;
        this.resetConfig = resetConfig;
        this.activateConfig = activateConfig;
        this.deactivateConfig = deactivateConfig;
    }

    @PostMapping
    ResponseEntity<Void> create(@PathVariable UUID supplierId, @Valid @RequestBody TransferConfigRequest request) {
        return TransfersEdits.created(create.execute(new CreateSupplierTransferUseCase.Command(
                supplierId, AdminTransferInputs.cancellationPolicy(request.cancellationPolicy()), request.horizonDays(),
                request.releaseHours(), request.currency())));
    }

    @PutMapping("/config")
    ResponseEntity<Void> updateConfig(@PathVariable UUID supplierId, @Valid @RequestBody TransferConfigRequest request) {
        return TransfersEdits.noContent(updateConfig.execute(new UpdateConfigurationUseCase.Command(
                supplierId, AdminTransferInputs.cancellationPolicy(request.cancellationPolicy()), request.horizonDays(),
                request.releaseHours(), request.currency())));
    }

    @PostMapping("/config/reset")
    ResponseEntity<Void> resetConfig(@PathVariable UUID supplierId) {
        return TransfersEdits.noContent(resetConfig.execute(new ResetConfigurationUseCase.Command(supplierId)));
    }

    @PostMapping("/config/activate")
    ResponseEntity<Void> activateConfig(@PathVariable UUID supplierId) {
        return TransfersEdits.noContent(activateConfig.execute(new ActivateConfigurationUseCase.Command(supplierId)));
    }

    @PostMapping("/config/deactivate")
    ResponseEntity<Void> deactivateConfig(@PathVariable UUID supplierId) {
        return TransfersEdits.noContent(deactivateConfig.execute(
                new DeactivateConfigurationUseCase.Command(supplierId)));
    }
}
