package com.example.demo.promocode.internal.domain;

import com.example.demo.shared.domain.money.Currency;
import jakarta.persistence.Column;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import java.math.BigDecimal;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * One recorded use of a promo code by a confirmed order — the audit row behind attribution and the
 * {@code redeemed_count} counter on {@link PromoCode} (which can be rebuilt from these). The unique
 * {@code order_id} makes recording idempotent: an order redeems a code at most once, however often the
 * confirmation is replayed.
 */
@Entity
@Table(name = "promo_code_redemptions", indexes = {
        @Index(name = "idx_promo_redemptions_code", columnList = "promo_code_id"),
        @Index(name = "ux_promo_redemptions_order", columnList = "order_id", unique = true)})
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PromoCodeRedemption {

    @Id
    @Column(name = "id")
    private UUID id;

    @Column(name = "promo_code_id", nullable = false)
    private UUID promoCodeId;

    @Column(name = "order_id", nullable = false)
    private UUID orderId;

    @Column(name = "redeemed_at", nullable = false)
    private Instant redeemedAt;

    /**
     * Who redeemed it — null for a guest checkout, which is why a customer-scoped code refuses guests: with no
     * id there is nothing to check "one use each" against. Also what makes the per-customer and per-partner
     * report answerable at all.
     */
    @Column(name = "customer_id")
    private UUID customerId;

    /** What the discount actually took off, so the report can total money rather than count rows. */
    @Column(name = "discount_amount")
    private BigDecimal discountAmount;

    @Enumerated(EnumType.STRING)
    @Column(name = "discount_currency", length = 3)
    private Currency discountCurrency;

    /**
     * When the order was called off and the redemption gave the use back; null while it stands.
     *
     * <p>Reversal is a stamp rather than a delete: the fact that this code was used and then refunded is the
     * more interesting half of an attribution report, and deleting the row would tell a partner's statistics
     * that the booking never happened.
     */
    @Column(name = "reversed_at")
    private Instant reversedAt;

    private PromoCodeRedemption(UUID id, UUID promoCodeId, UUID orderId, UUID customerId,
            BigDecimal discountAmount, Currency discountCurrency) {
        this.id = id;
        this.promoCodeId = promoCodeId;
        this.orderId = orderId;
        this.customerId = customerId;
        this.discountAmount = discountAmount;
        this.discountCurrency = discountCurrency;
        this.redeemedAt = Instant.now();
    }

    /** Record that {@code orderId} consumed {@code promoCodeId}, with who booked it and what it saved them. */
    public static PromoCodeRedemption record(UUID promoCodeId, UUID orderId, UUID customerId,
            BigDecimal discountAmount, Currency discountCurrency) {
        return new PromoCodeRedemption(UUID.randomUUID(), promoCodeId, orderId, customerId,
                discountAmount, discountCurrency);
    }

    /** The pre-attribution shape — kept so existing callers and fixtures still compile. */
    public static PromoCodeRedemption record(UUID promoCodeId, UUID orderId) {
        return record(promoCodeId, orderId, null, null, null);
    }

    /** Give the use back after a cancellation. Idempotent — reversing twice is the same as reversing once. */
    public void reverse() {
        if (reversedAt == null) {
            this.reversedAt = Instant.now();
        }
    }

    /** Whether this redemption still counts — a reversed one is history, not a consumed use. */
    public boolean stands() {
        return reversedAt == null;
    }

    public UUID customerId() {
        return customerId;
    }

    public BigDecimal discountAmount() {
        return discountAmount;
    }

    public Currency discountCurrency() {
        return discountCurrency;
    }

    public Instant reversedAt() {
        return reversedAt;
    }

    public UUID id() {
        return id;
    }

    public UUID promoCodeId() {
        return promoCodeId;
    }

    public UUID orderId() {
        return orderId;
    }

    public Instant redeemedAt() {
        return redeemedAt;
    }
}
