package com.example.demo.catalog.internal.web.supplier;

import com.example.demo.catalog.internal.application.usecases.excursion.transfer.AssignAreaTransferUseCase;
import com.example.demo.catalog.internal.application.usecases.excursion.transfer.ConfigureTransferUseCase;
import com.example.demo.catalog.internal.application.usecases.excursion.transfer.SetTransferRequirementUseCase;
import com.example.demo.catalog.internal.application.usecases.excursion.transfer.UnassignAreaTransferUseCase;
import com.example.demo.catalog.internal.web.ExcursionEdits;
import com.example.demo.catalog.internal.web.inputs.ConfigureTransferRequest;
import com.example.demo.catalog.internal.web.inputs.SetTransferRequirementRequest;
import com.example.demo.catalog.internal.web.inputs.TransferAreaInput;
import com.example.demo.security.CurrentSupplier;
import com.example.demo.security.UserRole;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Supplier API for editing the transfer arrangement of the caller's own excursion
 * ({@code /api/supplier/excursions/{id}/transfer}; ROLE_SUPPLIER). Scoped to {@link CurrentSupplier} (foreign
 * excursion → {@code 404}).
 */
@RestController
@RequestMapping("/api/supplier/excursions/{id}/transfer")
class ExcursionTransferSupplierController {

    private final SetTransferRequirementUseCase setRequirement;
    private final AssignAreaTransferUseCase assignAreaTransfer;
    private final UnassignAreaTransferUseCase unassignAreaTransfer;
    private final ConfigureTransferUseCase configureTransfer;

    ExcursionTransferSupplierController(
            SetTransferRequirementUseCase setRequirement, AssignAreaTransferUseCase assignAreaTransfer,
            UnassignAreaTransferUseCase unassignAreaTransfer, ConfigureTransferUseCase configureTransfer) {
        this.setRequirement = setRequirement;
        this.assignAreaTransfer = assignAreaTransfer;
        this.unassignAreaTransfer = unassignAreaTransfer;
        this.configureTransfer = configureTransfer;
    }

    @PatchMapping("/requirement")
    ResponseEntity<Void> requirement(
            @PathVariable UUID id, @Valid @RequestBody SetTransferRequirementRequest request,
            @CurrentSupplier UserRole.SupplierRole supplier) {
        return ExcursionEdits.noContent(setRequirement.execute(
                new SetTransferRequirementUseCase.Command(id, supplier.supplierId(), request.requirement())));
    }

    @PatchMapping("/areas")
    ResponseEntity<Void> assignArea(
            @PathVariable UUID id, @Valid @RequestBody TransferAreaInput request,
            @CurrentSupplier UserRole.SupplierRole supplier) {
        return ExcursionEdits.noContent(assignAreaTransfer.execute(new AssignAreaTransferUseCase.Command(
                id, supplier.supplierId(), request.areaId, request.amount, ExcursionEdits.pickupWindow(request))));
    }

    @DeleteMapping("/areas/{areaId}")
    ResponseEntity<Void> unassignArea(
            @PathVariable UUID id, @PathVariable UUID areaId, @CurrentSupplier UserRole.SupplierRole supplier) {
        return ExcursionEdits.noContent(unassignAreaTransfer.execute(
                new UnassignAreaTransferUseCase.Command(id, supplier.supplierId(), areaId)));
    }

    @PutMapping
    ResponseEntity<Void> configure(
            @PathVariable UUID id, @Valid @RequestBody ConfigureTransferRequest request,
            @CurrentSupplier UserRole.SupplierRole supplier) {
        return ExcursionEdits.noContent(configureTransfer.execute(new ConfigureTransferUseCase.Command(
                id, supplier.supplierId(), request.requirement(), ExcursionEdits.toAreaTransfers(request.areas()))));
    }
}
