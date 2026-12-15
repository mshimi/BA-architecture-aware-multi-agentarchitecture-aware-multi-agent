package com.example.demo.payment.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.math.BigDecimal;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.NoArgsConstructor;

/**
 * The real settlement data read back from Stripe when a payment succeeds: the payment-intent / charge /
 * balance-transaction ids, the gross / fee / net amounts as Stripe reports them (in the account's
 * <em>settlement</em> currency), the presentment→settlement exchange rate, the card details, the receipt URL,
 * and the raw Stripe {@code PaymentIntent} JSON (the faithful audit record). An embedded value object on
 * {@link PaymentTransaction}; every field is nullable — populated only when the post-payment read succeeds.
 */
@Embeddable
@Builder(access = AccessLevel.PACKAGE)
@AllArgsConstructor(access = AccessLevel.PACKAGE)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
class StripeSettlement {

    @Column(name = "payment_intent_id")
    private String paymentIntentId;

    @Column(name = "charge_id")
    private String chargeId;

    @Column(name = "balance_transaction_id")
    private String balanceTransactionId;

    /** Gross charged, in the {@link #settlementCurrency} (Stripe's balance-transaction {@code amount}). */
    @Column(name = "gross_amount", precision = 19, scale = 4)
    private BigDecimal grossAmount;

    /** The processor fee, in the {@link #settlementCurrency}. */
    @Column(name = "fee_amount", precision = 19, scale = 4)
    private BigDecimal feeAmount;

    /** Net of fees, in the {@link #settlementCurrency}. */
    @Column(name = "net_amount", precision = 19, scale = 4)
    private BigDecimal netAmount;

    /** The account's settlement currency (may differ from the charge currency on a cross-currency payment). */
    @Column(name = "settlement_currency", length = 3)
    private String settlementCurrency;

    /** {@code presentment × exchangeRate = settlement}; null when the charge is already in the settlement currency. */
    @Column(name = "exchange_rate", precision = 19, scale = 8)
    private BigDecimal exchangeRate;

    /** How the customer paid, in Stripe's terms ({@code card}, {@code paypal}, …) — the dashboard's "payment method". */
    @Column(name = "payment_method_type", length = 32)
    private String paymentMethodType;

    @Column(name = "card_brand")
    private String cardBrand;

    @Column(name = "card_last4", length = 4)
    private String cardLast4;

    @Column(name = "card_country", length = 2)
    private String cardCountry;

    @Column(name = "card_funding")
    private String cardFunding;

    @Column(name = "receipt_url")
    private String receiptUrl;

    /**
     * The raw Stripe {@code PaymentIntent} JSON (charge + balance transaction expanded) — the audit record,
     * stored with its PII stripped ({@link RawResponseRedaction}): the ledger facts live in their own
     * columns, and the customer's billing details do not belong duplicated outside Stripe forever (F9).
     */
    @Column(name = "raw_response", columnDefinition = "text")
    private String rawResponse;

    /** For the redaction sweep over rows written before redaction existed. */
    String rawResponse() {
        return rawResponse;
    }

    /** Replace the stored raw payload with its redacted form — the sweep's one write. */
    void redactRawResponse() {
        this.rawResponse = RawResponseRedaction.redact(rawResponse);
    }

    /**
     * The minimal settlement recorded when the post-payment read FAILS: only the payment-intent id, which
     * was on the webhook itself all along. Without it the {@code charge.updated} enrichment can never find
     * the row — exactly the transactions that most need enriching (transient read failure → estimated fee)
     * were unreachable, and the estimate became permanent (F2).
     */
    static StripeSettlement intentOnly(String paymentIntentId) {
        return StripeSettlement.builder().paymentIntentId(paymentIntentId).build();
    }

    /** The processor fee, in the settlement currency (used to derive the charge-currency fee). */
    BigDecimal feeAmount() {
        return feeAmount;
    }

    /** Net of fees, in the settlement currency — what Stripe will actually pay out for this charge. */
    BigDecimal netAmount() {
        return netAmount;
    }

    String paymentIntentId() {
        return paymentIntentId;
    }

    String paymentMethodType() {
        return paymentMethodType;
    }

    String settlementCurrency() {
        return settlementCurrency;
    }

    BigDecimal exchangeRate() {
        return exchangeRate;
    }
}
