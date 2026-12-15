package com.example.demo.transfers.internal.application.live;

import com.example.demo.shared.domain.money.Currency;
import com.example.demo.transfers.internal.domain.suppliertransfer.CancellationPolicy;
import com.example.demo.transfers.internal.domain.suppliertransfer.SupplierTransferConfig;
import com.example.demo.transfers.internal.domain.suppliertransfer.SupplierTransferConfigState;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/**
 * Source read the recompute uses over {@link SupplierTransferConfig}: the booking rules (cancellation policy,
 * booking window, currency) and config status for a supplier — snapshotted onto each of the transfer's live trips.
 * Package-private — used only by the live recompute in this package.
 */
interface ConfigLiveSourceRepository extends Repository<SupplierTransferConfig, UUID> {

    @Query("select new com.example.demo.transfers.internal.application.live.ConfigLiveSourceRepository$ConfigSource("
            + "c.cancellationPolicy, c.horizonDays, c.releaseHours, c.currency, c.state.status) "
            + "from SupplierTransferConfig c where c.supplierId = :supplierId")
    Optional<ConfigSource> findConfigBySupplier(@Param("supplierId") UUID supplierId);

    /** A transfer config's snapshot source: cancellation policy, booking window, currency and status. */
    record ConfigSource(CancellationPolicy cancellationPolicy, int horizonDays, int releaseHours, Currency currency,
                        SupplierTransferConfigState.Status status) {
    }
}
