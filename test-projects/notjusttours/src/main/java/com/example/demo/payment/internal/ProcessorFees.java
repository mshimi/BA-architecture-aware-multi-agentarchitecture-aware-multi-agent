package com.example.demo.payment.internal;

import com.example.demo.shared.domain.money.Money;
import java.math.BigDecimal;

/**
 * A modelled processor fee — roughly Stripe's standard card pricing ({@value #PERCENT}% + a small fixed amount).
 * Primary path reads the <em>actual</em> fee from the charge's balance transaction (see
 * {@code StripeSettlementReader#feeInChargeCurrency}); this is the fallback when the real fee can't be read (a
 * transient Stripe error) or is reported in a settlement currency the platform doesn't model, so a booking always
 * records a realistic net-of-fees figure.
 */
final class ProcessorFees {

    /** Percentage part of the modelled fee. */
    private static final BigDecimal PERCENT = new BigDecimal("2.9");

    /** Fixed part of the modelled fee, in the charge currency's major unit. */
    private static final BigDecimal FIXED = new BigDecimal("0.30");

    private ProcessorFees() {
    }

    /** The modelled fee on {@code amount}, in the same currency (never more than the amount). */
    static Money estimate(Money amount) {
        Money fee = amount.percentage(PERCENT).add(Money.of(FIXED, amount.currency()));
        return fee.compareTo(amount) > 0 ? amount : fee;
    }
}
