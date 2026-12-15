package com.example.demo.transfers.internal.queries;

import com.example.demo.shared.domain.money.Currency;
import com.example.demo.transfers.internal.domain.suppliertransfer.CancellationPolicy;
import com.example.demo.transfers.internal.domain.suppliertransfer.SupplierTransferConfigState;
import java.util.UUID;

/**
 * Admin read model for a supplier transfer — used for both the list rows and the detail header/config card. Carries
 * the aggregate's identity (keyed by {@code supplierId}, with the supplier's name resolved from the {@code supplier}
 * module), its derived, read-only metrics, and its configuration (booking rules + lifecycle status).
 */
public record TransferView(
        UUID supplierId,
        String supplierName,
        int activeVehicleCount,
        int activeTripCount,
        int coveredAreaCount,
        CancellationPolicy cancellationPolicy,
        int horizonDays,
        int releaseHours,
        Currency currency,
        SupplierTransferConfigState.Status configStatus) {
}
