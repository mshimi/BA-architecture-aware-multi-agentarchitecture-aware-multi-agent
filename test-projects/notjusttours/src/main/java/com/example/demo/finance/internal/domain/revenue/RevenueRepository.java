package com.example.demo.finance.internal.domain.revenue;

/**
 * The domain's door to stored revenues — a port, declared here and implemented by {@code infrastructure}. The
 * domain states what it needs and never learns how it is provided.
 */
public interface RevenueRepository {

    /**
     * Store {@code revenue}. The signature {@code CrudRepository} already has once its type variable resolves
     * to {@link Revenue}, so Spring Data binds it to its own implementation.
     */
    Revenue save(Revenue revenue);

    /** The one revenue of this booking ({@code BKG-XXXXXX}) — empty when none has been opened yet. */
    java.util.Optional<Revenue> findByBookingReference(String bookingReference);

    /** The revenues of these bookings — what the accountant selected for one transfer. */
    java.util.List<Revenue> findByBookingReferenceIn(java.util.Collection<String> bookingReferences);

    /**
     * Every revenue bought under one order — how a refund that names only the ORDER (a dashboard-made
     * Stripe refund knows nothing of bookings) finds the revenue it belongs to, when there is exactly one.
     */
    java.util.List<Revenue> findByOrderId(java.util.UUID orderId);

    /** Every revenue standing in {@code status} — the accountant's working list. */
    java.util.List<Revenue> findByStatus(RevenueStatus status);
}
