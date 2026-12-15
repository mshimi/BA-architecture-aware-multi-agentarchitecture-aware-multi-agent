package com.example.demo.finance.internal.domain.supplier;

import java.util.List;
import java.util.UUID;

/**
 * The domain's door to stored supplier adjustments — a port, declared here and implemented by
 * {@code infrastructure}.
 */
public interface SupplierAdjustmentRepository {

    /** Store {@code adjustment} — the signature {@code CrudRepository} already has, so Spring Data binds it. */
    SupplierAdjustment save(SupplierAdjustment adjustment);

    /** The adjustments the accountant selected, by id — the signature {@code CrudRepository} already has. */
    List<SupplierAdjustment> findAllById(Iterable<UUID> ids);

    /** One supplier's entries in one status — the account view, and how a payment batch is put together. */
    List<SupplierAdjustment> findBySupplierIdAndStatus(UUID supplierId, AdjustmentStatus status);
}
