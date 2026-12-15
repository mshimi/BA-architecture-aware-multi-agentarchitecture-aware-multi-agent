package com.example.demo.promocode.internal.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Persistence port for {@link PromoCode} — implemented over JPA in {@code internal.infrastructure}. */
public interface PromoCodeRepository {

    PromoCode save(PromoCode code);

    List<PromoCode> saveAll(List<PromoCode> codes);

    Optional<PromoCode> findById(UUID id);

    /**
     * Atomically take one redemption slot: increments the redeemed count only while the code is still active and
     * below {@code maxRedemptions}. Returns {@code false} when the code was deactivated or is already fully
     * redeemed — the caller has still been paid, so that is an ops signal, not a rejection.
     *
     * <p>Replaces load-{@code redeem()}-save, which was a lost-update race (no {@code @Version}) and enforced the
     * cap nowhere at write time.
     */
    boolean tryRedeem(UUID id);

    /**
     * Atomically give one redemption slot back after a cancellation — the mirror of {@link #tryRedeem}. Floored
     * at zero, because {@code tryRedeem} declines to increment past the cap: an order honoured beyond
     * {@code maxRedemptions} never took a slot, so reversing it must not hand back one that was never taken.
     * Deliberately blind to {@code active} — a code withdrawn between payment and cancellation still owes its
     * count back, and refusing here would leave it permanently overspent.
     */
    void releaseRedemption(UUID id);

    /** Lookup by the normalized (uppercase) code value — the resolver hot path (unique index). */
    Optional<PromoCode> findByCode(String normalizedCode);

    boolean existsByCode(String normalizedCode);

    List<PromoCode> findByPartnerId(UUID partnerId);

    List<PromoCode> findByBatchId(UUID batchId);

    List<PromoCode> findAllNewestFirst();
}
