package com.example.demo.transfers.internal.web.admin;

import com.example.demo.transfers.internal.application.usecases.vehicle.ActivateVehicleUseCase;
import com.example.demo.transfers.internal.application.usecases.vehicle.AssignVehicleImageUseCase;
import com.example.demo.transfers.internal.application.usecases.vehicle.ChangeVehicleMaxPaxUseCase;
import com.example.demo.transfers.internal.application.usecases.vehicle.DeactivateVehicleUseCase;
import com.example.demo.transfers.internal.application.usecases.vehicle.RegisterVehicleUseCase;
import com.example.demo.transfers.internal.application.usecases.vehicle.RemoveVehicleImageUseCase;
import com.example.demo.transfers.internal.application.usecases.vehicle.RetireVehicleUseCase;
import com.example.demo.transfers.internal.application.usecases.vehicle.UpdateVehicleFeaturesUseCase;
import com.example.demo.transfers.internal.web.TransfersEdits;
import com.example.demo.transfers.internal.web.admin.inputs.AdminTransferInputs;
import com.example.demo.transfers.internal.web.admin.inputs.AdminTransferInputs.FeaturesRequest;
import com.example.demo.transfers.internal.web.admin.inputs.AdminTransferInputs.MaxPaxRequest;
import com.example.demo.transfers.internal.web.admin.inputs.AdminTransferInputs.RegisterVehicleRequest;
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
 * Admin API for the vehicles of a given supplier's transfer
 * ({@code /api/admin/transfers/{supplierId}/vehicles}; ROLE_ADMIN). Register, edit capacity / features, manage the
 * photo, and toggle the lifecycle (activate / deactivate / retire — retiring cascades to the vehicle's trips).
 */
@RestController
@RequestMapping("/api/admin/transfers/{supplierId}/vehicles")
class TransferVehicleAdminController {

    private final RegisterVehicleUseCase registerVehicle;
    private final ChangeVehicleMaxPaxUseCase changeMaxPax;
    private final UpdateVehicleFeaturesUseCase updateFeatures;
    private final AssignVehicleImageUseCase assignImage;
    private final RemoveVehicleImageUseCase removeImage;
    private final ActivateVehicleUseCase activate;
    private final DeactivateVehicleUseCase deactivate;
    private final RetireVehicleUseCase retire;

    TransferVehicleAdminController(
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
    ResponseEntity<Void> register(@PathVariable UUID supplierId, @Valid @RequestBody RegisterVehicleRequest request) {
        return TransfersEdits.created(registerVehicle.execute(new RegisterVehicleUseCase.Command(
                supplierId, request.vehicleId(), request.maxPax(),
                AdminTransferInputs.features(request.features()))));
    }

    @PatchMapping("/{vehicleId}/max-pax")
    ResponseEntity<Void> maxPax(@PathVariable UUID supplierId, @PathVariable UUID vehicleId,
                                @Valid @RequestBody MaxPaxRequest request) {
        return TransfersEdits.noContent(changeMaxPax.execute(
                new ChangeVehicleMaxPaxUseCase.Command(supplierId, vehicleId, request.maxPax())));
    }

    @PutMapping("/{vehicleId}/features")
    ResponseEntity<Void> features(@PathVariable UUID supplierId, @PathVariable UUID vehicleId,
                                  @Valid @RequestBody FeaturesRequest request) {
        return TransfersEdits.noContent(updateFeatures.execute(new UpdateVehicleFeaturesUseCase.Command(
                supplierId, vehicleId, AdminTransferInputs.features(request))));
    }

    @PostMapping("/{vehicleId}/image")
    ResponseEntity<Void> uploadImage(@PathVariable UUID supplierId, @PathVariable UUID vehicleId,
                                     @RequestPart("file") MultipartFile file) {
        return TransfersEdits.noContent(assignImage.execute(
                new AssignVehicleImageUseCase.Command(supplierId, vehicleId, file)));
    }

    @DeleteMapping("/{vehicleId}/image")
    ResponseEntity<Void> deleteImage(@PathVariable UUID supplierId, @PathVariable UUID vehicleId) {
        return TransfersEdits.noContent(removeImage.execute(
                new RemoveVehicleImageUseCase.Command(supplierId, vehicleId)));
    }

    @PostMapping("/{vehicleId}/activate")
    ResponseEntity<Void> activateVehicle(@PathVariable UUID supplierId, @PathVariable UUID vehicleId) {
        return TransfersEdits.noContent(activate.execute(new ActivateVehicleUseCase.Command(supplierId, vehicleId)));
    }

    @PostMapping("/{vehicleId}/deactivate")
    ResponseEntity<Void> deactivateVehicle(@PathVariable UUID supplierId, @PathVariable UUID vehicleId) {
        return TransfersEdits.noContent(deactivate.execute(
                new DeactivateVehicleUseCase.Command(supplierId, vehicleId)));
    }

    @PostMapping("/{vehicleId}/retire")
    ResponseEntity<Void> retireVehicle(@PathVariable UUID supplierId, @PathVariable UUID vehicleId) {
        return TransfersEdits.noContent(retire.execute(new RetireVehicleUseCase.Command(supplierId, vehicleId)));
    }
}
