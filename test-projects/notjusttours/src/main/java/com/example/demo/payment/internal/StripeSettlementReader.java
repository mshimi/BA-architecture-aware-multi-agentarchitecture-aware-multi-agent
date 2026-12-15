package com.example.demo.payment.internal;

import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.money.Money;
import com.stripe.StripeClient;
import com.stripe.model.BalanceTransaction;
import com.stripe.model.Charge;
import com.stripe.model.PaymentIntent;
import com.stripe.param.PaymentIntentRetrieveParams;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Reads the real settlement (fee / net / card / receipt) back from Stripe for a paid payment intent, and derives the
 * processor fee in the charge currency. Extracted from {@link StripeWebhookController} so both the webhook and the
 * startup reconciliation ({@link StripePaymentGateway#reconcile}) share one implementation instead of duplicating the
 * balance-transaction read. Every read is best-effort — it returns {@code null} rather than throwing, so a payment is
 * never blocked on a Stripe call (the fee then falls back to {@link ProcessorFees#estimate}).
 */
@Component
class StripeSettlementReader {

    private static final Logger log = LoggerFactory.getLogger(StripeSettlementReader.class);

    private final StripeClient stripe;
    private final int webhookReadTimeoutMs;

    StripeSettlementReader(StripeClient stripe,
            @org.springframework.beans.factory.annotation.Value("${stripe.webhook-read-timeout-ms:5000}")
            int webhookReadTimeoutMs) {
        this.stripe = stripe;
        this.webhookReadTimeoutMs = webhookReadTimeoutMs;
    }

    /**
     * {@link #readSettlement(String)} under the webhook's own, much shorter read timeout (F8). The client's
     * default 30s is fine for a startup sweep; inside a webhook delivery it outlives Stripe's ~10s patience,
     * so a slow read used to guarantee a redelivery on top of the slow read. Capped here, a failure simply
     * falls back to the estimate and {@code charge.updated} enriches later — the F2 path.
     */
    StripeSettlement readSettlementForWebhook(String paymentIntentId) {
        return readSettlement(paymentIntentId,
                com.stripe.net.RequestOptions.builder().setReadTimeout(webhookReadTimeoutMs).build());
    }

    /**
     * Retrieve the {@code PaymentIntent} (expanding the charge and its balance transaction) and capture the charge /
     * balance-transaction ids, the gross / fee / net (in the account's settlement currency), the exchange rate, the
     * card details, the receipt URL and the raw JSON. Returns {@code null} (never throws) when the read fails.
     */
    StripeSettlement readSettlement(String paymentIntentId) {
        return readSettlement(paymentIntentId, null);
    }

    private StripeSettlement readSettlement(String paymentIntentId, com.stripe.net.RequestOptions options) {
        if (paymentIntentId == null) {
            return null;
        }
        try {
            PaymentIntent intent = stripe.paymentIntents().retrieve(paymentIntentId,
                    PaymentIntentRetrieveParams.builder().addExpand("latest_charge.balance_transaction").build(),
                    options);
            Charge charge = intent.getLatestChargeObject();
            BalanceTransaction txn = charge == null ? null : charge.getBalanceTransactionObject();

            StripeSettlement.StripeSettlementBuilder settlement = StripeSettlement.builder()
                    .paymentIntentId(intent.getId())
                    .rawResponse(RawResponseRedaction.redact(intent.toJson()));

            if (charge != null) {
                settlement.chargeId(charge.getId()).receiptUrl(charge.getReceiptUrl());
                var details = charge.getPaymentMethodDetails();
                if (details != null) {
                    settlement.paymentMethodType(details.getType()); // "card", "paypal", …
                }
                var card = details == null ? null : details.getCard();
                if (card != null) {
                    settlement.cardBrand(card.getBrand()).cardLast4(card.getLast4())
                            .cardCountry(card.getCountry()).cardFunding(card.getFunding());
                }
            }
            if (txn != null) {
                int digits = fractionDigits(txn.getCurrency());
                settlement.balanceTransactionId(txn.getId())
                        .settlementCurrency(txn.getCurrency() == null ? null : txn.getCurrency().toUpperCase(Locale.ROOT))
                        .grossAmount(minorToMajor(txn.getAmount(), digits))
                        .feeAmount(minorToMajor(txn.getFee(), digits))
                        .netAmount(minorToMajor(txn.getNet(), digits))
                        .exchangeRate(txn.getExchangeRate());
            }
            return settlement.build();
        } catch (Exception e) {
            log.warn("Could not read the Stripe settlement for payment intent {} — using the fee estimate: {}",
                    paymentIntentId, e.getMessage());
            return null;
        }
    }

    /**
     * The processor fee in the <em>charge</em> currency (what the finance SALE accrual balances in). Uses Stripe's
     * real fee directly when the settlement currency is the charge currency, converts it via the balance
     * transaction's exchange rate for a cross-currency charge, and falls back to the modelled estimate only when
     * neither is available.
     */
    Money feeInChargeCurrency(StripeSettlement settlement, Money charged) {
        if (settlement != null && settlement.feeAmount() != null && settlement.settlementCurrency() != null) {
            if (settlement.settlementCurrency().equalsIgnoreCase(charged.currency().name())) {
                return Money.of(settlement.feeAmount(), charged.currency());
            }
            BigDecimal rate = settlement.exchangeRate();
            if (rate != null && rate.signum() != 0) {
                // presentment × rate = settlement, so settlement ÷ rate = presentment (the charge currency).
                BigDecimal fee = settlement.feeAmount()
                        .divide(rate, charged.currency().fractionDigits(), RoundingMode.HALF_UP);
                return Money.of(fee, charged.currency());
            }
        }
        return ProcessorFees.estimate(charged);
    }

    private static BigDecimal minorToMajor(Long minor, int fractionDigits) {
        return minor == null ? null : BigDecimal.valueOf(minor).movePointLeft(fractionDigits);
    }

    /** Stripe amounts are in the currency's minor unit; resolve its fraction digits (default 2 for what we handle). */
    private static int fractionDigits(String currencyCode) {
        try {
            return Currency.fromCode(currencyCode.toUpperCase(Locale.ROOT)).fractionDigits();
        } catch (RuntimeException e) {
            return 2;
        }
    }
}
