package com.example.demo.catalog.internal.web.admin;

import com.example.demo.catalog.internal.application.usecases.commercial.stopsale.AddStopSaleUseCase;
import com.example.demo.catalog.internal.application.usecases.commercial.stopsale.RemoveStopSaleUseCase;
import com.example.demo.catalog.internal.application.usecases.commercial.stopsale.ReplaceStopSaleUseCase;
import com.example.demo.catalog.internal.web.CommercialsEdits;
import com.example.demo.catalog.internal.web.inputs.AddStopSaleRequest;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Admin API for an excursion's stop-sales ({@code /api/admin/excursions/{id}/commercials/stop-sales}; ROLE_ADMIN):
 * POST to add a stop-sale (shut a set of departures), DELETE to remove (lift) one by id. Domain failures are
 * mapped by {@code CommercialsExceptionAdvice}.
 */
@RestController
@RequestMapping("/api/admin/excursions/{id}/commercials/stop-sales")
class StopSaleAdminController {

    private final AddStopSaleUseCase addStopSale;
    private final RemoveStopSaleUseCase removeStopSale;
    private final ReplaceStopSaleUseCase replaceStopSale;

    StopSaleAdminController(AddStopSaleUseCase addStopSale, RemoveStopSaleUseCase removeStopSale,
            ReplaceStopSaleUseCase replaceStopSale) {
        this.addStopSale = addStopSale;
        this.removeStopSale = removeStopSale;
        this.replaceStopSale = replaceStopSale;
    }

    @PostMapping
    ResponseEntity<StopSaleCreatedResponse> add(@PathVariable UUID id, @Valid @RequestBody AddStopSaleRequest request) {
        UUID stopSaleId = CommercialsEdits.orThrow(addStopSale.execute(
                new AddStopSaleUseCase.Command(id, CommercialsEdits.toStopSaleInput(request))));
        return ResponseEntity.status(HttpStatus.CREATED).body(new StopSaleCreatedResponse(stopSaleId.toString()));
    }

    /** The UI's "edit": lifts the target and adds the corrected stop-sale in one transaction (immutable rows). */
    @PutMapping("/{stopSaleId}")
    ResponseEntity<StopSaleCreatedResponse> replace(@PathVariable UUID id, @PathVariable UUID stopSaleId,
            @Valid @RequestBody AddStopSaleRequest request) {
        UUID newStopSaleId = CommercialsEdits.orThrow(replaceStopSale.execute(
                new ReplaceStopSaleUseCase.Command(id, stopSaleId, CommercialsEdits.toStopSaleInput(request))));
        return ResponseEntity.ok(new StopSaleCreatedResponse(newStopSaleId.toString()));
    }

    @DeleteMapping("/{stopSaleId}")
    ResponseEntity<Void> remove(@PathVariable UUID id, @PathVariable UUID stopSaleId) {
        return CommercialsEdits.noContent(removeStopSale.execute(new RemoveStopSaleUseCase.Command(id, stopSaleId)));
    }

    /** Success body: the id of the newly added stop-sale. */
    record StopSaleCreatedResponse(String stopSaleId) {
    }
}
