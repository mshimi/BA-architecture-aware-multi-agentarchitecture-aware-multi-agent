package com.example.demo.promocode.internal.infrastructure;

import com.example.demo.promocode.internal.domain.PromoCode;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Spring Data backing store for {@link PromoCode} — used only by its adapter. */
interface PromoCodeJpaRepository extends JpaRepository<PromoCode, UUID> {

    /**
     * Increment {@code redeemed_count} only while the code is still active and under its cap, in one statement.
     * Returns the number of rows updated: 1 when the slot was taken, 0 when the code was deactivated or already
     * fully redeemed.
     *
     * <p>This is the cap. It used to exist only in {@code checkEligibility} at *apply* time, which is hours before
     * payment triggers the redemption — so any number of orders could hold the last slot of a code and all of them
     * pay. The old increment was also a read-modify-write on an entity with no {@code @Version}, so concurrent
     * redemptions silently lost updates and {@code FULLY_REDEEMED} fired late.
     *
     * <p>{@code clearAutomatically}/{@code flushAutomatically} keep the persistence context honest: any pending
     * change is written before the statement, and stale copies of the row are dropped afterwards.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update PromoCode c
               set c.redeemedCount = c.redeemedCount + 1
             where c.id = :id
               and c.active = true
               and (c.maxRedemptions is null or c.redeemedCount < c.maxRedemptions)
            """)
    int tryRedeem(@Param("id") UUID id);

    /**
     * Give one slot back. The {@code redeemedCount > 0} guard is what keeps the counter from going negative when
     * a redemption that never took a slot (honoured past the cap) is reversed.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update PromoCode c
               set c.redeemedCount = c.redeemedCount - 1
             where c.id = :id
               and c.redeemedCount > 0
            """)
    int releaseRedemption(@Param("id") UUID id);

    Optional<PromoCode> findByCode(String code);

    boolean existsByCode(String code);

    List<PromoCode> findByPartnerId(UUID partnerId);

    List<PromoCode> findByBatchId(UUID batchId);

    List<PromoCode> findAllByOrderByCreatedAtDesc();
}
