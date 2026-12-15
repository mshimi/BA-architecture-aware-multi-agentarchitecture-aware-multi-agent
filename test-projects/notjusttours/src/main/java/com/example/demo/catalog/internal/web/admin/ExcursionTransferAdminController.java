package com.example.demo.catalog.internal.web.admin;

import com.example.demo.catalog.internal.application.usecases.excursion.transfer.AssignAreaTransferUseCase;
import com.example.demo.catalog.internal.application.usecases.excursion.transfer.ConfigureTransferUseCase;
import com.example.demo.catalog.internal.application.usecases.excursion.transfer.SetTransferRequirementUseCase;
import com.example.demo.catalog.internal.application.usecases.excursion.transfer.UnassignAreaTransferUseCase;
import com.example.demo.catalog.internal.web.ExcursionEdits;
import com.example.demo.catalog.internal.web.inputs.ConfigureTransferRequest;
import com.example.demo.catalog.internal.web.inputs.SetTransferRequirementRequest;
import com.example.demo.catalog.internal.web.inputs.TransferAreaInput;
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
 * Admin API for editing an excursion's transfer arrangement ({@code /api/admin/excursions/{id}/transfer};
 * ROLE_ADMIN): set the requirement, assign / unassign a per-area rule, or wholesale-configure. Areas are
 * validated to exist and be active by the use cases.
 */
@RestController
@RequestMapping("/api/admin/excursions/{id}/transfer")
class ExcursionTransferAdminController {

    private final SetTransferRequirementUseCase setRequirement;
    private final AssignAreaTransferUseCase assignAreaTransfer;
    private final UnassignAreaTransferUseCase unassignAreaTransfer;
    private final ConfigureTransferUseCase configureTransfer;

    ExcursionTransferAdminController(
            SetTransferRequirementUseCase setRequirement, AssignAreaTransferUseCase assignAreaTransfer,
            UnassignAreaTransferUseCase unassignAreaTransfer, ConfigureTransferUseCase configureTransfer) {
        this.setRequirement = setRequirement;
        this.assignAreaTransfer = assignAreaTransfer;
        this.unassignAreaTransfer = unassignAreaTransfer;
        this.configureTransfer = configureTransfer;
    }

    @PatchMapping("/requirement")
    ResponseEntity<Void> requirement(@PathVariable UUID id, @Valid @RequestBody SetTransferRequirementRequest request) {
        return ExcursionEdits.noContent(setRequirement.execute(
                new SetTransferRequirementUseCase.Command(id, null, request.requirement())));
    }

    @PatchMapping("/areas")
    ResponseEntity<Void> assignArea(@PathVariable UUID id, @Valid @RequestBody TransferAreaInput request) {
        return ExcursionEdits.noContent(assignAreaTransfer.execute(new AssignAreaTransferUseCase.Command(
                id, null, request.areaId, request.amount, ExcursionEdits.pickupWindow(request))));
    }

    @DeleteMapping("/areas/{areaId}")
    ResponseEntity<Void> unassignArea(@PathVariable UUID id, @PathVariable UUID areaId) {
        return ExcursionEdits.noContent(unassignAreaTransfer.execute(
                new UnassignAreaTransferUseCase.Command(id, null, areaId)));
    }

    @PutMapping
    ResponseEntity<Void> configure(@PathVariable UUID id, @Valid @RequestBody ConfigureTransferRequest request) {
        return ExcursionEdits.noContent(configureTransfer.execute(new ConfigureTransferUseCase.Command(
                id, null, request.requirement(), ExcursionEdits.toAreaTransfers(request.areas()))));
    }
}
