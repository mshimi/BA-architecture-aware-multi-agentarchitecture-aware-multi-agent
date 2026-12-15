package com.example.demo.promocode.internal.infrastructure;

import com.example.demo.promocode.internal.domain.PromoCodeRedemption;
import com.example.demo.promocode.internal.domain.PromoCodeRedemptionRepository.RedemptionCount;
import com.example.demo.promocode.internal.domain.PromoCodeRedemptionRepository.RedemptionMoney;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/** Spring Data backing store for {@link PromoCodeRedemption} — used only by its adapter. */
interface PromoCodeRedemptionJpaRepository extends JpaRepository<PromoCodeRedemption, UUID> {

    boolean existsByOrderId(UUID orderId);

    long countByPromoCodeId(UUID promoCodeId);

    /** Standing (not reversed) redemption of this code by this customer — the "one use each" probe. */
    boolean existsByPromoCodeIdAndCustomerIdAndReversedAtIsNull(UUID promoCodeId, UUID customerId);

    java.util.Optional<PromoCodeRedemption> findByOrderId(UUID orderId);

    List<PromoCodeRedemption> findByPromoCodeIdOrderByRedeemedAtDesc(UUID promoCodeId);

    /**
     * Usage counts per code, grouped in the database and windowed on {@code redeemedAt} (half-open — the
     * adapter substitutes epoch/far-future for open bounds, so the bind parameters are always non-null).
     * {@code distinctCustomers} counts everyone who used the code including those whose booking was later
     * cancelled — the question "how many different people did this code reach" is about reach, and a
     * cancellation does not un-reach them.
     */
    @Query("""
            select new com.example.demo.promocode.internal.domain.PromoCodeRedemptionRepository$RedemptionCount(
                       r.promoCodeId,
                       count(r),
                       sum(case when r.reversedAt is null then 1L else 0L end),
                       sum(case when r.discountAmount is null then 1L else 0L end),
                       count(distinct r.customerId),
                       min(r.redeemedAt),
                       max(r.redeemedAt))
              from PromoCodeRedemption r
             where r.redeemedAt >= :from and r.redeemedAt < :till
             group by r.promoCodeId
            """)
    List<RedemptionCount> countsByCodeBetween(Instant from, Instant till);

    /** Discount totals per code and currency; rows with no captured amount are excluded, and counted above. */
    @Query("""
            select new com.example.demo.promocode.internal.domain.PromoCodeRedemptionRepository$RedemptionMoney(
                       r.promoCodeId,
                       r.discountCurrency,
                       sum(case when r.reversedAt is null then r.discountAmount else 0 end),
                       sum(case when r.reversedAt is not null then r.discountAmount else 0 end))
              from PromoCodeRedemption r
             where r.discountAmount is not null
               and r.discountCurrency is not null
               and r.redeemedAt >= :from and r.redeemedAt < :till
             group by r.promoCodeId, r.discountCurrency
            """)
    List<RedemptionMoney> moneyByCodeBetween(Instant from, Instant till);
}
