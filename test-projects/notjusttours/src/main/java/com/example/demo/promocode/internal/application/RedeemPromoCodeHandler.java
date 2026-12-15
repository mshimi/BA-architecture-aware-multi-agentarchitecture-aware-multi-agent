package com.example.demo.promocode.internal.application;

import com.example.demo.promocode.PromoCodeRedemptions;
import com.example.demo.promocode.internal.domain.PromoCode;
import com.example.demo.promocode.internal.domain.PromoCodeException;
import com.example.demo.promocode.internal.domain.PromoCodeRedemption;
import com.example.demo.promocode.internal.domain.PromoCodeRedemptionRepository;
import com.example.demo.promocode.internal.domain.PromoCodeRepository;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.money.Currency;
import java.math.BigDecimal;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.annotation.Transactional;

/**
 * The {@link PromoCodeRedemptions} port: records that a paid order consumed a promo code — one
 * {@link PromoCodeRedemption} audit row plus the {@code redeemed_count} bump on the code, in one transaction.
 * Idempotent per order — replaying a confirmation is a no-op (guarded by {@code existsByOrderId} + the unique
 * {@code order_id} index). Called directly by the booking module's on-paid listener (a port call, not an event),
 * so no {@code promocode → booking} dependency forms.
 */
@UseCase
public class RedeemPromoCodeHandler implements PromoCodeRedemptions {

    private static final Logger log = LoggerFactory.getLogger(RedeemPromoCodeHandler.class);

    private final PromoCodeRepository promoCodes;
    private final PromoCodeRedemptionRepository redemptions;

    RedeemPromoCodeHandler(PromoCodeRepository promoCodes, PromoCodeRedemptionRepository redemptions) {
        this.promoCodes = promoCodes;
        this.redemptions = redemptions;
    }

    /** Record that {@code orderId} consumed {@code promoCodeId}; a replayed order changes nothing. */
    @Override
    @Transactional
    public void record(UUID promoCodeId, UUID orderId) {
        record(promoCodeId, orderId, null, null, null);
    }

    @Override
    @Transactional
    public void record(UUID promoCodeId, UUID orderId, UUID customerId, BigDecimal discountAmount,
            Currency discountCurrency) {
        if (redemptions.existsByOrderId(orderId)) {
            return;
        }
        if (promoCodes.findById(promoCodeId).isEmpty()) {
            throw new PromoCodeException.CodeNotFound(promoCodeId);
        }
        // The audit row goes in either way: the customer has already paid and the discount was already granted, so
        // refusing here would only lose the record of it. The count is what is guarded.
        redemptions.save(PromoCodeRedemption.record(promoCodeId, orderId, customerId, discountAmount,
                discountCurrency));

        if (!promoCodes.tryRedeem(promoCodeId)) {
            // Deactivated or already at maxRedemptions between apply and payment. Not an error the customer can act
            // on — an ops/marketing signal that a code was honoured past its limit. The redemption rows remain the
            // true record of what was spent; redeemed_count deliberately stops at the cap.
            log.warn("Promo code {} was redeemed by order {} while inactive or already fully redeemed — the "
                    + "discount was honoured (the customer had paid); redeemed_count left at its cap",
                    promoCodeId, orderId);
        }
    }

    /** Give back the use {@code orderId} took. Unknown order, or one that used no code — nothing to do. */
    @Override
    @Transactional
    public void reverse(UUID orderId) {
        redemptions.findByOrderId(orderId)
                // Already reversed: stop here rather than release a second slot. Cancellation events are
                // at-least-once, so this guard — not the caller — is what makes reversal safe to replay.
                .filter(PromoCodeRedemption::stands)
                .ifPresent(redemption -> {
                    redemption.reverse();
                    redemptions.save(redemption);
                    promoCodes.releaseRedemption(redemption.promoCodeId());
                    log.info("Promo code {} released by cancelled order {} — the use is spendable again",
                            redemption.promoCodeId(), orderId);
                });
    }
}
