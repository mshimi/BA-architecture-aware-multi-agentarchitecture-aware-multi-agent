package com.example.demo.transfers.internal.web.supplier;

import com.example.demo.security.CurrentSupplier;
import com.example.demo.security.UserRole;
import com.example.demo.transfers.internal.application.usecases.vehicle.ActivateVehicleUseCase;
import com.example.demo.transfers.internal.application.usecases.vehicle.AssignVehicleImageUseCase;
import com.example.demo.transfers.internal.application.usecases.vehicle.ChangeVehicleMaxPaxUseCase;
import com.example.demo.transfers.internal.application.usecases.vehicle.DeactivateVehicleUseCase;
import com.example.demo.transfers.internal.application.usecases.vehicle.RegisterVehicleUseCase;
import com.example.demo.transfers.internal.application.usecases.vehicle.RemoveVehicleImageUseCase;
import com.example.demo.transfers.internal.application.usecases.vehicle.RetireVehicleUseCase;
import com.example.demo.transfers.internal.application.usecases.vehicle.UpdateVehicleFeaturesUseCase;
import com.example.demo.transfers.internal.web.TransfersEdits;
import com.example.demo.transfers.internal.web.supplier.inputs.SupplierTransferInputs;
import com.example.demo.transfers.internal.web.supplier.inputs.SupplierTransferInputs.FeaturesRequest;
import com.example.demo.transfers.internal.web.supplier.inputs.SupplierTransferInputs.MaxPaxRequest;
import com.example.demo.transfers.internal.web.supplier.inputs.SupplierTransferInputs.RegisterVehicleRequest;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Supplier API for the vehicles of the caller's own transfer ({@code /api/supplier/transfer/vehicles};
 * ROLE_SUPPLIER). Scoped to the authenticated {@link CurrentSupplier} — the transfer is loaded by their
 * {@code supplierId}. Same operations as the admin controller (register, edit, image, lifecycle).
 */
@RestController
@RequestMapping("/api/supplier/transfer/vehicles")
class TransferVehicleSupplierController {

    private final RegisterVehicleUseCase registerVehicle;
    private final ChangeVehicleMaxPaxUseCase changeMaxPax;
    private final UpdateVehicleFeaturesUseCase updateFeatures;
    private final AssignVehicleImageUseCase assignImage;
    private final RemoveVehicleImageUseCase removeImage;
    private final ActivateVehicleUseCase activate;
    private final DeactivateVehicleUseCase deactivate;
    private final RetireVehicleUseCase retire;

    TransferVehicleSupplierController(
            RegisterVehicleUseCase registerVehicle, ChangeVehicleMaxPaxUseCase changeMaxPax,
            UpdateVehicleFeaturesUseCase updateFeatures, AssignVehicleImageUseCase assignImage,
            RemoveVehicleImageUseCase removeImage, ActivateVehicleUseCase activate,
            DeactivateVehicleUseCase deactivate, RetireVehicleUseCase retire) {
        this.registerVehicle = registerVehicle;
        this.changeMaxPax = changeMaxPax;
        this.updateFeatures = updateFeatures;
        this.assignImage = assignImage;
        this.removeImage = removeImage;
        this.activate = activate;
        this.deactivate = deactivate;
        this.retire = retire;
    }

    @PostMapping
    ResponseEntity<Void> register(@Valid @RequestBody RegisterVehicleRequest request,
                                  @CurrentSupplier UserRole.SupplierRole supplier) {
        return TransfersEdits.created(registerVehicle.execute(new RegisterVehicleUseCase.Command(
                supplier.supplierId(), request.vehicleId(), request.maxPax(),
                SupplierTransferInputs.features(request.features()))));
    }

    @PatchMapping("/{vehicleId}/max-pax")
    ResponseEntity<Void> maxPax(@PathVariable UUID vehicleId, @Valid @RequestBody MaxPaxRequest request,
                                @CurrentSupplier UserRole.SupplierRole supplier) {
        return TransfersEdits.noContent(changeMaxPax.execute(
                new ChangeVehicleMaxPaxUseCase.Command(supplier.supplierId(), vehicleId, request.maxPax())));
    }

    @PutMapping("/{vehicleId}/features")
    ResponseEntity<Void> features(@PathVariable UUID vehicleId, @Valid @RequestBody FeaturesRequest request,
                                  @CurrentSupplier UserRole.SupplierRole supplier) {
        return TransfersEdits.noContent(updateFeatures.execute(new UpdateVehicleFeaturesUseCase.Command(
                supplier.supplierId(), vehicleId, SupplierTransferInputs.features(request))));
    }

    @PostMapping("/{vehicleId}/image")
    ResponseEntity<Void> uploadImage(@PathVariable UUID vehicleId, @RequestPart("file") MultipartFile file,
                                     @CurrentSupplier UserRole.SupplierRole supplier) {
        return TransfersEdits.noContent(assignImage.execute(
                new AssignVehicleImageUseCase.Command(supplier.supplierId(), vehicleId, file)));
    }

    @DeleteMapping("/{vehicleId}/image")
    ResponseEntity<Void> deleteImage(@PathVariable UUID vehicleId, @CurrentSupplier UserRole.SupplierRole supplier) {
        return TransfersEdits.noContent(removeImage.execute(
                new RemoveVehicleImageUseCase.Command(supplier.supplierId(), vehicleId)));
    }

    @PostMapping("/{vehicleId}/activate")
    ResponseEntity<Void> activateVehicle(@PathVariable UUID vehicleId,
                                         @CurrentSupplier UserRole.SupplierRole supplier) {
        return TransfersEdits.noContent(activate.execute(
                new ActivateVehicleUseCase.Command(supplier.supplierId(), vehicleId)));
    }

    @PostMapping("/{vehicleId}/deactivate")
    ResponseEntity<Void> deactivateVehicle(@PathVariable UUID vehicleId,
                                           @CurrentSupplier UserRole.SupplierRole supplier) {
        return TransfersEdits.noContent(deactivate.execute(
                new DeactivateVehicleUseCase.Command(supplier.supplierId(), vehicleId)));
    }

    @PostMapping("/{vehicleId}/retire")
    ResponseEntity<Void> retireVehicle(@PathVariable UUID vehicleId,
                                       @CurrentSupplier UserRole.SupplierRole supplier) {
        return TransfersEdits.noContent(retire.execute(
                new RetireVehicleUseCase.Command(supplier.supplierId(), vehicleId)));
    }
}
