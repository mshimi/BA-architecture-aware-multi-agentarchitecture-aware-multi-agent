package com.example.demo.promocode.internal.domain;

import com.example.demo.shared.domain.money.Currency;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Persistence port for {@link PromoCodeRedemption} — implemented over JPA in {@code internal.infrastructure}. */
public interface PromoCodeRedemptionRepository {

    PromoCodeRedemption save(PromoCodeRedemption redemption);

    /** Whether {@code orderId} already redeemed a code — the idempotency guard for recording. */
    boolean existsByOrderId(UUID orderId);

    /** Audit-side count for one code (the source of truth {@code redeemed_count} can be rebuilt from). */
    long countByPromoCodeId(UUID promoCodeId);

    /**
     * Whether {@code customerId} already holds a standing redemption of this code — the "one use each" check
     * for a customer-scoped code. A REVERSED redemption does not count: a cancelled booking gives the use back.
     */
    boolean existsStandingForCustomer(UUID promoCodeId, UUID customerId);

    /** The redemption an order made, standing or reversed — what a cancellation reverses. */
    java.util.Optional<PromoCodeRedemption> findByOrderId(UUID orderId);

    /** Every redemption of one code, newest first — the line detail behind a single code's report. */
    List<PromoCodeRedemption> findByPromoCodeIdNewestFirst(UUID promoCodeId);

    /**
     * Per-code usage counts, aggregated in the database. One grouped query for the whole estate rather than
     * loading redemption rows: unlike codes (a few thousand at most) redemptions grow with every paid order.
     *
     * <p>Windowed on {@code redeemedAt}, half-open {@code [from, till)}; either bound may be null for
     * open-ended. Reversals count by when the use HAPPENED, not when it was given back — a January report
     * re-read in March shows January's uses, some of them since reversed.
     */
    List<RedemptionCount> countsByCode(Instant from, Instant till);

    /**
     * Per-code, per-currency discount totals. Grouped by currency and never summed across it — a single
     * "total given away" over a mixed-currency estate would be a number with no meaning. Windowed like
     * {@link #countsByCode(Instant, Instant)}.
     */
    List<RedemptionMoney> moneyByCode(Instant from, Instant till);

    /**
     * How much a code was used. {@code withoutAmount} is the count of redemptions recorded before the discount
     * amount was captured (or by the legacy two-argument {@code record}) — the report shows it so an admin can
     * see that the money total covers fewer redemptions than the count, rather than reading an understated
     * figure as the truth.
     */
    record RedemptionCount(UUID promoCodeId, long total, long standing, long withoutAmount,
            long distinctCustomers, Instant firstAt, Instant lastAt) {

        /** Uses given back by a cancellation — the difference between what was recorded and what still stands. */
        public long reversed() {
            return total - standing;
        }
    }

    /** What a code took off in one currency, split by whether the booking survived. */
    record RedemptionMoney(UUID promoCodeId, Currency currency, BigDecimal standingAmount,
            BigDecimal reversedAmount) {
    }
}
