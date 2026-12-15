package com.example.demo.cart.internal.cart.domain;

import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.money.Money;
import jakarta.persistence.AttributeOverride;
import jakarta.persistence.AttributeOverrides;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * The limits a {@link Cart} is validated against — how many items it may hold, how many of a given kind, and how
 * much it may be worth. A JPA entity (so the limits can be tuned and stored per deployment) with a well-known
 * singleton row; {@link #defaultConfig()} supplies the built-in defaults used until a stored config exists.
 */
@Entity
@Table(name = "cart_configs")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CartConfig {

    /** The fixed id of the singleton default configuration. */
    private static final UUID DEFAULT_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");

    @Id
    private UUID id;

    /** Maximum number of items allowed in a cart. */
    private int maxElements;

    /** Maximum number of excursion items allowed in a cart. */
    private int maxExcursionItems;

    /** Maximum number of transfer items allowed in a cart. */
    private int maxTransferItems;

    /** Maximum total value a cart may reach. */
    @Embedded
    @AttributeOverrides({
        @AttributeOverride(name = "amount", column = @Column(name = "max_value_amount")),
        @AttributeOverride(name = "currency", column = @Column(name = "max_value_currency"))
    })
    private Money maxValue;

    /** How long a newly added item is held before it expires — the cart hold TTL, in minutes. */
    private int holdMinutes;

    /**
     * ON-REQUEST: how long the supplier has to answer a submitted booking request, in hours. Wrapper (not a
     * primitive) because rows written before the column existed load as null — {@link #requestAnswerHours()}
     * supplies the default then.
     */
    @Column(name = "request_answer_hours")
    private Integer requestAnswerHours;

    /** ON-REQUEST: how long the customer has to pay after the supplier's yes, in hours. Wrapper, like its twin. */
    @Column(name = "pay_after_confirmation_hours")
    private Integer payAfterConfirmationHours;

    /** When this configuration was created — the newest row is the active one. */
    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    private CartConfig(UUID id, int maxElements, int maxExcursionItems, int maxTransferItems, Money maxValue,
            int holdMinutes, int requestAnswerHours, int payAfterConfirmationHours) {
        this.id = id;
        this.maxElements = maxElements;
        this.maxExcursionItems = maxExcursionItems;
        this.maxTransferItems = maxTransferItems;
        this.maxValue = maxValue;
        this.holdMinutes = holdMinutes;
        this.requestAnswerHours = requestAnswerHours;
        this.payAfterConfirmationHours = payAfterConfirmationHours;
        this.createdAt = Instant.now();
    }

    /**
     * A fresh, tuned configuration (new id, stamped now) — the admin write path. The adapter treats the
     * newest row as active and refuses the default id, so tuning always APPENDS: the previous rows stay as
     * the config history.
     */
    public static CartConfig of(int maxElements, int maxExcursionItems, int maxTransferItems, Money maxValue,
            int holdMinutes, int requestAnswerHours, int payAfterConfirmationHours) {
        if (maxElements < 1 || maxExcursionItems < 1 || maxTransferItems < 1 || holdMinutes < 1
                || requestAnswerHours < 1 || payAfterConfirmationHours < 1) {
            throw new IllegalArgumentException("every cart-config limit must be at least 1");
        }
        if (maxValue == null || !maxValue.isPositive()) {
            throw new IllegalArgumentException("maxValue must be a positive amount");
        }
        return new CartConfig(UUID.randomUUID(), maxElements, maxExcursionItems, maxTransferItems, maxValue,
                holdMinutes, requestAnswerHours, payAfterConfirmationHours);
    }

    /** The built-in default limits, under the singleton id. */
    public static CartConfig defaultConfig() {
        return new CartConfig(
            DEFAULT_ID,
            20,
            10,
            10,
            Money.of(BigDecimal.valueOf(3_000), Currency.EUR),
            30,
            DEFAULT_REQUEST_ANSWER_HOURS,
            DEFAULT_PAY_AFTER_CONFIRMATION_HOURS);
    }

    /** The supplier's default answer window (docs/features/on-request-booking.md §9). */
    public static final int DEFAULT_REQUEST_ANSWER_HOURS = 24;

    /** The customer's default pay-after-yes window (docs/features/on-request-booking.md §9). */
    public static final int DEFAULT_PAY_AFTER_CONFIRMATION_HOURS = 48;

    public UUID id() {
        return id;
    }

    public int maxElements() {
        return maxElements;
    }

    public int maxExcursionItems() {
        return maxExcursionItems;
    }

    public int maxTransferItems() {
        return maxTransferItems;
    }

    public Money maxValue() {
        return maxValue;
    }

    public int holdMinutes() {
        return holdMinutes;
    }

    /** ON-REQUEST: the supplier's answer window in hours (default when the stored row predates the column). */
    public int requestAnswerHours() {
        return requestAnswerHours == null ? DEFAULT_REQUEST_ANSWER_HOURS : requestAnswerHours;
    }

    /** ON-REQUEST: the customer's pay-after-yes window in hours (default when the stored row predates the column). */
    public int payAfterConfirmationHours() {
        return payAfterConfirmationHours == null ? DEFAULT_PAY_AFTER_CONFIRMATION_HOURS : payAfterConfirmationHours;
    }

    public Instant createdAt() {
        return createdAt;
    }
}