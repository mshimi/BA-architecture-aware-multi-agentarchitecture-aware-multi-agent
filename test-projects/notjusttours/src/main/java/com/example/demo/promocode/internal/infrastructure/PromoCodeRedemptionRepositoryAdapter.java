package com.example.demo.promocode.internal.infrastructure;

import com.example.demo.promocode.internal.domain.PromoCodeRedemption;
import com.example.demo.promocode.internal.domain.PromoCodeRedemptionRepository;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Repository;

/** {@link PromoCodeRedemptionRepository} over Spring Data JPA. */
@Repository
class PromoCodeRedemptionRepositoryAdapter implements PromoCodeRedemptionRepository {

    /**
     * Stand-ins for an open report window, so the JPQL keeps plain non-null comparisons (a nullable bind in
     * a where-clause is a Postgres type-inference gamble). Epoch predates every redemption; year 9999 is far
     * past any, and still comfortably inside the timestamp range.
     */
    private static final Instant OPEN_START = Instant.EPOCH;
    private static final Instant OPEN_END = Instant.parse("9999-12-31T00:00:00Z");

    private final PromoCodeRedemptionJpaRepository jpa;

    PromoCodeRedemptionRepositoryAdapter(PromoCodeRedemptionJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public PromoCodeRedemption save(PromoCodeRedemption redemption) {
        return jpa.save(redemption);
    }

    @Override
    public boolean existsByOrderId(UUID orderId) {
        return jpa.existsByOrderId(orderId);
    }

    @Override
    public long countByPromoCodeId(UUID promoCodeId) {
        return jpa.countByPromoCodeId(promoCodeId);
    }

    @Override
    public boolean existsStandingForCustomer(UUID promoCodeId, UUID customerId) {
        return jpa.existsByPromoCodeIdAndCustomerIdAndReversedAtIsNull(promoCodeId, customerId);
    }

    @Override
    public java.util.Optional<PromoCodeRedemption> findByOrderId(UUID orderId) {
        return jpa.findByOrderId(orderId);
    }

    @Override
    public java.util.List<PromoCodeRedemption> findByPromoCodeIdNewestFirst(UUID promoCodeId) {
        return jpa.findByPromoCodeIdOrderByRedeemedAtDesc(promoCodeId);
    }

    @Override
    public java.util.List<RedemptionCount> countsByCode(Instant from, Instant till) {
        return jpa.countsByCodeBetween(from == null ? OPEN_START : from, till == null ? OPEN_END : till);
    }

    @Override
    public java.util.List<RedemptionMoney> moneyByCode(Instant from, Instant till) {
        return jpa.moneyByCodeBetween(from == null ? OPEN_START : from, till == null ? OPEN_END : till);
    }
}
