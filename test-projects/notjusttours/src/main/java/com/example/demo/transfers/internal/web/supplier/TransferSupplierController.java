package com.example.demo.transfers.internal.web.supplier;

import com.example.demo.security.CurrentSupplier;
import com.example.demo.security.UserRole;
import com.example.demo.transfers.internal.application.usecases.config.ActivateConfigurationUseCase;
import com.example.demo.transfers.internal.application.usecases.config.DeactivateConfigurationUseCase;
import com.example.demo.transfers.internal.application.usecases.config.ResetConfigurationUseCase;
import com.example.demo.transfers.internal.application.usecases.config.UpdateConfigurationUseCase;
import com.example.demo.transfers.internal.application.usecases.create.CreateSupplierTransferUseCase;
import com.example.demo.transfers.internal.web.TransfersEdits;
import com.example.demo.transfers.internal.web.supplier.inputs.SupplierTransferInputs;
import com.example.demo.transfers.internal.web.supplier.inputs.SupplierTransferInputs.TransferConfigRequest;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Supplier API for the caller's own transfer ({@code /api/supplier/transfer}; ROLE_SUPPLIER): create it, and
 * manage its configuration. Scoped to the authenticated {@link CurrentSupplier} — the transfer is keyed by their
 * {@code supplierId}. Vehicles and trips are managed by the sibling {@code .../vehicles} and {@code .../trips}
 * controllers.
 */
@RestController
@RequestMapping("/api/supplier/transfer")
class TransferSupplierController {

    private final CreateSupplierTransferUseCase create;
    private final UpdateConfigurationUseCase updateConfig;
    private final ResetConfigurationUseCase resetConfig;
    private final ActivateConfigurationUseCase activateConfig;
    private final DeactivateConfigurationUseCase deactivateConfig;

    TransferSupplierController(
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
    ResponseEntity<Void> create(@Valid @RequestBody TransferConfigRequest request,
                                @CurrentSupplier UserRole.SupplierRole supplier) {
        return TransfersEdits.created(create.execute(new CreateSupplierTransferUseCase.Command(
                supplier.supplierId(), SupplierTransferInputs.cancellationPolicy(request.cancellationPolicy()),
                request.horizonDays(), request.releaseHours(), request.currency())));
    }

    @PutMapping("/config")
    ResponseEntity<Void> updateConfig(@Valid @RequestBody TransferConfigRequest request,
                                      @CurrentSupplier UserRole.SupplierRole supplier) {
        return TransfersEdits.noContent(updateConfig.execute(new UpdateConfigurationUseCase.Command(
                supplier.supplierId(), SupplierTransferInputs.cancellationPolicy(request.cancellationPolicy()),
                request.horizonDays(), request.releaseHours(), request.currency())));
    }

    @PostMapping("/config/reset")
    ResponseEntity<Void> resetConfig(@CurrentSupplier UserRole.SupplierRole supplier) {
        return TransfersEdits.noContent(resetConfig.execute(
                new ResetConfigurationUseCase.Command(supplier.supplierId())));
    }

    @PostMapping("/config/activate")
    ResponseEntity<Void> activateConfig(@CurrentSupplier UserRole.SupplierRole supplier) {
        return TransfersEdits.noContent(activateConfig.execute(
                new ActivateConfigurationUseCase.Command(supplier.supplierId())));
    }

    @PostMapping("/config/deactivate")
    ResponseEntity<Void> deactivateConfig(@CurrentSupplier UserRole.SupplierRole supplier) {
        return TransfersEdits.noContent(deactivateConfig.execute(
                new DeactivateConfigurationUseCase.Command(supplier.supplierId())));
    }
}
