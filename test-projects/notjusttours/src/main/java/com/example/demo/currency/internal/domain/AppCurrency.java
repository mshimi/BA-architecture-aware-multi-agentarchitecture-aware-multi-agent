package com.example.demo.currency.internal.domain;

import com.example.demo.shared.domain.money.Currency;
import com.example.demo.currency.CurrencyEvent;
import com.example.demo.currency.CurrencyException;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.springframework.data.domain.AbstractAggregateRoot;

/**
 * Persisted mutable state for a single supported currency — one row per {@link Currency}.
 *
 * <p>Ported from the Go {@code currency/domain.Currency} struct. In DDD terms it is an internal
 * <em>member</em> of the {@link CurrencyCatalog} aggregate — the set-wide rule "exactly one base
 * currency" spans all currencies, so the catalog (not an individual row) owns that invariant and is
 * the only thing that may mutate these members (mutators are package-private).
 *
 * <p>It nevertheless extends Spring Data's {@link AbstractAggregateRoot} purely for the
 * <em>mechanics</em> of event publication: because each row is persisted through a Spring Data JPA
 * repository, the {@link CurrencyEvent}s it {@code registerEvent(...)}s in its mutators are
 * published automatically when the repository saves it (and then cleared). The catalog orchestrates;
 * the events fire from here on save.
 */
@Entity
@Table(name = "currencies")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AppCurrency extends AbstractAggregateRoot<AppCurrency> {

    @Id
    @Enumerated(EnumType.STRING)
    private Currency code;

    private boolean active;
    private boolean base;
    private boolean sales;

    @Embedded
    private ExchangeRate exchangeRate;

    /**
     * When the rate was last set ({@link #assignExchangeRate} / {@link #assignBase}); null while there
     * is no rate, or on rows that predate the column. Rates are manual-only, so this is the staleness
     * signal the admin screen shows. Kept on the entity rather than inside the {@link ExchangeRate} VO
     * so it never leaks into the VO's value equality.
     */
    private Instant rateUpdatedAt;

    private Instant createdAt;
    private Instant updatedAt;

    private AppCurrency(Currency code) {
        this.code = code;
        this.createdAt = Instant.now();
        this.updatedAt = this.createdAt;
        this.active = false;
        this.base = false;
        this.sales = false;
    }

    static AppCurrency register(Currency code) {
        AppCurrency currency = new AppCurrency(code);
        currency.registerEvent(new CurrencyEvent.Registered(code));
        return currency;
    }

    public Currency code() {
        return code;
    }

    public boolean isActive() {
        return active;
    }

    public boolean isBase() {
        return base;
    }

    public boolean isSales() {
        return sales;
    }

    Optional<ExchangeRate> exchangeRate() {
        return Optional.ofNullable(exchangeRate);
    }

    /** When the current rate was last set, or empty while there is no rate / on pre-column rows. */
    Optional<Instant> rateUpdatedAt() {
        return Optional.ofNullable(rateUpdatedAt);
    }

    // --- Package-private mutators (managed by CurrencyCatalog) ---
    // Each registers its domain event only when it actually changes state, so no-ops stay silent.

    boolean activate() {
        if (active) return false;
        if (exchangeRate == null) throw new CurrencyException.ExchangeRateRequired(code);
        active = true;
        registerEvent(new CurrencyEvent.Activated(code));
        return touch();
    }

    boolean deactivate() {
        if (!active) return false;
        if (base) throw new CurrencyException.BaseCurrencyCannotBeDeactivated(code);
        // sales ⇒ active: enableForSales requires an active currency, so losing active must drop
        // sales too — otherwise the switcher lists a currency the resolver refuses.
        disableForSales();
        active = false;
        registerEvent(new CurrencyEvent.Deactivated(code));
        return touch();
    }

    boolean enableForSales() {
        if (!active) throw new CurrencyException.CurrencyNotActive(code);
        if (exchangeRate == null) throw new CurrencyException.ExchangeRateRequired(code);
        if (sales) return false;
        sales = true;
        registerEvent(new CurrencyEvent.EnabledForSales(code));
        return touch();
    }

    boolean disableForSales() {
        if (!sales) return false;
        sales = false;
        registerEvent(new CurrencyEvent.DisabledForSales(code));
        return touch();
    }

    /**
     * Promotes this currency to base. This is the system's <em>bootstrap</em> operation: the base's
     * rate to itself is intrinsically {@code 1}, so it self-activates and mints that rate rather than
     * requiring a pre-existing one — otherwise the very first base could never be created (nothing
     * can be activated without a rate, and no rate can be quoted without a base).
     *
     * @param previousBase the currency that was base before, or {@code null} if there was none
     */
    void assignBase(Currency previousBase) {
        if (base) return;
        base = true;
        if (!active) {
            active = true;
            registerEvent(new CurrencyEvent.Activated(code));
        }
        exchangeRate = ExchangeRate.of(BigDecimal.ONE, code);
        rateUpdatedAt = Instant.now();
        registerEvent(new CurrencyEvent.BaseChanged(code, previousBase));
        touch();
    }

    void clearBase() {
        if (!base) return;
        base = false;
        touch();
    }

    /**
     * Removes the exchange rate (e.g. because the base currency changed, so the rate — quoted against
     * the old base — is now meaningless). A currency cannot be sold <em>or active</em> without a rate
     * ({@link #activate()} enforces exactly that), so this pulls the currency out of sales and — for
     * non-base members — deactivates it too, mirroring the Go reference's {@code invalidateForRebase}.
     * Idempotent.
     */
    boolean clearExchangeRate() {
        boolean changed = false;
        if (sales) {
            sales = false;
            registerEvent(new CurrencyEvent.DisabledForSales(code));
            changed = true;
        }
        if (active && !base) {
            active = false;
            registerEvent(new CurrencyEvent.Deactivated(code));
            changed = true;
        }
        if (exchangeRate != null) {
            exchangeRate = null;
            rateUpdatedAt = null;
            changed = true;
        }
        if (changed) touch();
        return changed;
    }

    boolean assignExchangeRate(ExchangeRate rate) {
        if (rate == null) throw new IllegalArgumentException("Exchange rate must not be null");
        if (rate.equals(exchangeRate)) return false; // idempotent: no event, no timestamp bump
        exchangeRate = rate;
        rateUpdatedAt = Instant.now();
        registerEvent(new CurrencyEvent.ExchangeRateUpdated(code, rate.rateToBase(), rate.baseCurrency()));
        return touch();
    }

    private boolean touch() {
        this.updatedAt = Instant.now();
        return true; // Returns true to cleanly exit mutators
    }
}