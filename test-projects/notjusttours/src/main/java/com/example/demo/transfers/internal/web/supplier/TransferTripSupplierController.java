package com.example.demo.transfers.internal.web.supplier;

import com.example.demo.security.CurrentSupplier;
import com.example.demo.security.UserRole;
import com.example.demo.transfers.internal.application.usecases.trip.ActivateTripUseCase;
import com.example.demo.transfers.internal.application.usecases.trip.DeactivateTripUseCase;
import com.example.demo.transfers.internal.application.usecases.trip.RegisterTripUseCase;
import com.example.demo.transfers.internal.application.usecases.trip.RemoveTripUseCase;
import com.example.demo.transfers.internal.web.TransfersEdits;
import com.example.demo.transfers.internal.web.supplier.inputs.SupplierTransferInputs.RegisterTripRequest;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Supplier API for the trips of the caller's own transfer ({@code /api/supplier/transfer/trips}; ROLE_SUPPLIER).
 * Scoped to the authenticated {@link CurrentSupplier}. Same operations as the admin controller.
 */
@RestController
@RequestMapping("/api/supplier/transfer/trips")
class TransferTripSupplierController {

    private final RegisterTripUseCase registerTrip;
    private final RemoveTripUseCase removeTrip;
    private final ActivateTripUseCase activate;
    private final DeactivateTripUseCase deactivate;

    TransferTripSupplierController(RegisterTripUseCase registerTrip, RemoveTripUseCase removeTrip,
                                   ActivateTripUseCase activate, DeactivateTripUseCase deactivate) {
        this.registerTrip = registerTrip;
        this.removeTrip = removeTrip;
        this.activate = activate;
        this.deactivate = deactivate;
    }

    @PostMapping
    ResponseEntity<Void> register(@Valid @RequestBody RegisterTripRequest request,
                                  @CurrentSupplier UserRole.SupplierRole supplier) {
        return TransfersEdits.created(registerTrip.execute(new RegisterTripUseCase.Command(
                supplier.supplierId(), request.vehicleId(), request.startArea(), request.targetArea(),
                request.amount(), request.roundTrip())));
    }

    @DeleteMapping("/{tripId}")
    ResponseEntity<Void> remove(@PathVariable UUID tripId, @CurrentSupplier UserRole.SupplierRole supplier) {
        return TransfersEdits.noContent(removeTrip.execute(
                new RemoveTripUseCase.Command(supplier.supplierId(), tripId)));
    }

    @PostMapping("/{tripId}/activate")
    ResponseEntity<Void> activateTrip(@PathVariable UUID tripId, @CurrentSupplier UserRole.SupplierRole supplier) {
        return TransfersEdits.noContent(activate.execute(
                new ActivateTripUseCase.Command(supplier.supplierId(), tripId)));
    }

    @PostMapping("/{tripId}/deactivate")
    ResponseEntity<Void> deactivateTrip(@PathVariable UUID tripId, @CurrentSupplier UserRole.SupplierRole supplier) {
        return TransfersEdits.noContent(deactivate.execute(
                new DeactivateTripUseCase.Command(supplier.supplierId(), tripId)));
    }
}
