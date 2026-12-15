package com.example.demo.finance.internal.domain.cost;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * The domain's door to stored costs — a port, declared here and implemented by {@code infrastructure}. The
 * domain states what it needs and never learns how it is provided.
 */
public interface CostRepository {

    /** Store {@code cost} — the signature {@code CrudRepository} already has, so Spring Data binds it. */
    Cost save(Cost cost);

    /** The costs the accountant selected, by id — the signature {@code CrudRepository} already has. */
    List<Cost> findAllById(Iterable<UUID> ids);

    /** The one cost of this service — empty when its booking has never closed. */
    Optional<Cost> findByServiceId(UUID serviceId);

    /** Every cost of one booking — what a reopening voids together. */
    List<Cost> findByBookingReference(String bookingReference);

    /** Every cost standing in {@code status} — the accountant's working list. */
    List<Cost> findByStatus(CostStatus status);

    /** The working list narrowed to one supplier — how a payment batch is put together. */
    List<Cost> findBySupplierIdAndStatus(UUID supplierId, CostStatus status);
}
