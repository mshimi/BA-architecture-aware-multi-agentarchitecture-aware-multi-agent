package com.example.demo.transfers.internal.domain.suppliertransfer;

import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.money.Money;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.Objects;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * Configuration for a {@link SupplierTransfer} — a plain entity within the supplier-transfer aggregate (not an
 * aggregate root of its own). Carries the booking rules a transfer runs by: the {@link CancellationPolicy
 * cancellation policy}, the booking {@code horizonDays} (how far ahead bookings open), the {@code releaseHours}
 * (how many hours before departure bookings close), the pricing {@link Currency currency} and its
 * {@link SupplierTransferConfigState lifecycle state}. A supplier transfer always has a config — a missing one
 * falls back to {@link #defaults(UUID)}. No getters.
 */
@Entity
@Table(name = "supplier_transfer_configs")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SupplierTransferConfig {

    // ── Defaults (used by defaults(...) and as the aggregate's fallback config) ─────
    private static final int DEFAULT_HORIZON_DAYS = 365;
    private static final int DEFAULT_RELEASE_HOURS = 48;
    private static final Currency DEFAULT_CURRENCY = Currency.EUR;

    @Id
    private UUID id;

    @Column(name = "supplier_id", nullable = false)
    private UUID supplierId;

    /** The refund schedule applied to this transfer's cancellations — a tiered policy, stored as a JSON document. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "cancellation_policy", nullable = false)
    private CancellationPolicy cancellationPolicy;

    /** The booking horizon — how many days ahead bookings open. */
    @Column(name = "horizon_days", nullable = false)
    private int horizonDays;

    /** The release window — how many hours before departure bookings close. */
    @Column(name = "release_hours", nullable = false)
    private int releaseHours;

    /** The currency this transfer's prices are quoted in. */
    @Enumerated(EnumType.STRING)
    @Column(name = "currency", length = 3, nullable = false)
    private Currency currency;

    /** The lifecycle state (status) of the configuration. */
    @Embedded
    private SupplierTransferConfigState state;

    /** Create a configuration with explicit values (in the initial/active state). */
    public static SupplierTransferConfig create(UUID supplierId, CancellationPolicy cancellationPolicy,
                                                int horizonDays, int releaseHours, Currency currency) {
        SupplierTransferConfig config = new SupplierTransferConfig();
        config.id = UUID.randomUUID();
        config.supplierId = Objects.requireNonNull(supplierId, "supplierId");
        config.cancellationPolicy = Objects.requireNonNull(cancellationPolicy, "cancellationPolicy");
        config.horizonDays = requireNonNegative(horizonDays, "horizonDays");
        config.releaseHours = requireNonNegative(releaseHours, "releaseHours");
        config.currency = Objects.requireNonNull(currency, "currency");
        config.state = SupplierTransferConfigState.initial();
        return config;
    }

    /** The default configuration for a supplier — sensible defaults in the default currency. */
    public static SupplierTransferConfig defaults(UUID supplierId) {
        return create(supplierId, CancellationPolicy.defaults(), DEFAULT_HORIZON_DAYS, DEFAULT_RELEASE_HOURS,
                DEFAULT_CURRENCY);
    }

    /**
     * Replace the booking rules: cancellation policy, booking horizon, release window and currency. Returns
     * {@code true} when the currency changed, so the caller can react (the old trips are priced in the old one).
     */
    public boolean update(CancellationPolicy cancellationPolicy, int horizonDays, int releaseHours, Currency currency) {
        Objects.requireNonNull(currency, "currency");
        boolean currencyChanged = currency != this.currency;
        this.cancellationPolicy = Objects.requireNonNull(cancellationPolicy, "cancellationPolicy");
        this.horizonDays = requireNonNegative(horizonDays, "horizonDays");
        this.releaseHours = requireNonNegative(releaseHours, "releaseHours");
        this.currency = currency;
        return currencyChanged;
    }

    /** Activate the configuration. */
    public void activate() {
        this.state = SupplierTransferConfigState.of(SupplierTransferConfigState.Status.ACTIVE);
    }

    /** Deactivate the configuration. */
    public void deactivate() {
        this.state = SupplierTransferConfigState.of(SupplierTransferConfigState.Status.INACTIVE);
    }

    /** Price {@code amount} in this configuration's currency — the single place a transfer's currency lives. */
    public Money price(BigDecimal amount) {
        return Money.of(amount, currency);
    }

    /**
     * The pricing currency. Exposed so the aggregate can detect that a <em>replacement</em> config changes it:
     * {@link #update} reports the change itself, but {@code resetConfiguration} swaps the whole entity for the
     * defaults and therefore has to compare across the swap (D2).
     */
    public Currency currency() {
        return currency;
    }

    private static int requireNonNegative(int value, String field) {
        if (value < 0) {
            throw new IllegalArgumentException(field + " must not be negative");
        }
        return value;
    }
}
