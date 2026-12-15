package com.example.demo.catalog.internal.web.admin;

import com.example.demo.catalog.internal.application.usecases.commercial.bulk.BulkPriceAdjustmentUseCase;
import com.example.demo.catalog.internal.application.usecases.commercial.bulk.BulkStopSaleUseCase;
import com.example.demo.catalog.internal.web.CommercialsEdits;
import com.example.demo.catalog.internal.web.inputs.AddStopSaleRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Bulk commercials operations across many excursions ({@code /api/admin/excursions/commercials/bulk};
 * ROLE_ADMIN). Both operations are atomic (one bad excursion id fails the whole batch) and honour row
 * immutability — a bulk price adjustment is N ordinary replaces, a bulk stop-sale is N ordinary stop-sales.
 * Both take {@code dryRun=true} for the preview step the UI shows before applying.
 */
@RestController
@RequestMapping("/api/admin/excursions/commercials/bulk")
class CommercialBulkAdminController {

    private final BulkStopSaleUseCase bulkStopSale;
    private final BulkPriceAdjustmentUseCase bulkPriceAdjustment;

    CommercialBulkAdminController(BulkStopSaleUseCase bulkStopSale,
            BulkPriceAdjustmentUseCase bulkPriceAdjustment) {
        this.bulkStopSale = bulkStopSale;
        this.bulkPriceAdjustment = bulkPriceAdjustment;
    }

    /** Shut the same period across the selected excursions (weather day, public holiday). */
    @PostMapping("/stop-sales")
    ResponseEntity<List<BulkStopSaleUseCase.Line>> stopSales(@Valid @RequestBody BulkStopSaleRequest request) {
        List<BulkStopSaleUseCase.Line> lines = CommercialsEdits.orThrow(bulkStopSale.execute(
                new BulkStopSaleUseCase.Command(request.excursionIds(),
                        CommercialsEdits.toStopSaleInput(request.stopSale()), request.isDryRun())));
        return ResponseEntity.ok(lines);
    }

    /** Adjust every active price rule of the selected excursions by a signed percentage. */
    @PostMapping("/price-adjustment")
    ResponseEntity<List<BulkPriceAdjustmentUseCase.Line>> priceAdjustment(
            @Valid @RequestBody BulkPriceAdjustmentRequest request) {
        List<BulkPriceAdjustmentUseCase.Line> lines = CommercialsEdits.orThrow(bulkPriceAdjustment.execute(
                new BulkPriceAdjustmentUseCase.Command(request.excursionIds(), request.percentage(),
                        request.isDryRun())));
        return ResponseEntity.ok(lines);
    }

    record BulkStopSaleRequest(@NotEmpty List<UUID> excursionIds, @NotNull @Valid AddStopSaleRequest stopSale,
            Boolean dryRun) {

        boolean isDryRun() {
            return Boolean.TRUE.equals(dryRun);
        }
    }

    /** Percentage bounded to ±90 — beyond that it is almost certainly a typo, not a price strategy. */
    record BulkPriceAdjustmentRequest(@NotEmpty List<UUID> excursionIds,
            @NotNull @DecimalMin("-90") @DecimalMax("90") BigDecimal percentage, Boolean dryRun) {

        boolean isDryRun() {
            return Boolean.TRUE.equals(dryRun);
        }
    }
}
