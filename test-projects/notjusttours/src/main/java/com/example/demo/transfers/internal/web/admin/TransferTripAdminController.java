package com.example.demo.transfers.internal.web.admin;

import com.example.demo.transfers.internal.application.usecases.trip.ActivateTripUseCase;
import com.example.demo.transfers.internal.application.usecases.trip.DeactivateTripUseCase;
import com.example.demo.transfers.internal.application.usecases.trip.RegisterTripUseCase;
import com.example.demo.transfers.internal.application.usecases.trip.RemoveTripUseCase;
import com.example.demo.transfers.internal.web.TransfersEdits;
import com.example.demo.transfers.internal.web.admin.inputs.AdminTransferInputs.RegisterTripRequest;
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
 * Admin API for the trips of a given supplier's transfer ({@code /api/admin/transfers/{supplierId}/trips};
 * ROLE_ADMIN). Register a trip (priced in the transfer's configured currency), remove it, and toggle its state.
 */
@RestController
@RequestMapping("/api/admin/transfers/{supplierId}/trips")
class TransferTripAdminController {

    private final RegisterTripUseCase registerTrip;
    private final RemoveTripUseCase removeTrip;
    private final ActivateTripUseCase activate;
    private final DeactivateTripUseCase deactivate;

    TransferTripAdminController(RegisterTripUseCase registerTrip, RemoveTripUseCase removeTrip,
                                ActivateTripUseCase activate, DeactivateTripUseCase deactivate) {
        this.registerTrip = registerTrip;
        this.removeTrip = removeTrip;
        this.activate = activate;
        this.deactivate = deactivate;
    }

    @PostMapping
    ResponseEntity<Void> register(@PathVariable UUID supplierId, @Valid @RequestBody RegisterTripRequest request) {
        return TransfersEdits.created(registerTrip.execute(new RegisterTripUseCase.Command(
                supplierId, request.vehicleId(), request.startArea(), request.targetArea(), request.amount(),
                request.roundTrip())));
    }

    @DeleteMapping("/{tripId}")
    ResponseEntity<Void> remove(@PathVariable UUID supplierId, @PathVariable UUID tripId) {
        return TransfersEdits.noContent(removeTrip.execute(new RemoveTripUseCase.Command(supplierId, tripId)));
    }

    @PostMapping("/{tripId}/activate")
    ResponseEntity<Void> activateTrip(@PathVariable UUID supplierId, @PathVariable UUID tripId) {
        return TransfersEdits.noContent(activate.execute(new ActivateTripUseCase.Command(supplierId, tripId)));
    }

    @PostMapping("/{tripId}/deactivate")
    ResponseEntity<Void> deactivateTrip(@PathVariable UUID supplierId, @PathVariable UUID tripId) {
        return TransfersEdits.noContent(deactivate.execute(new DeactivateTripUseCase.Command(supplierId, tripId)));
    }
}
