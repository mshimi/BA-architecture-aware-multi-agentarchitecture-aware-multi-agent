package com.example.demo.currency.internal.domain;

import com.example.demo.shared.domain.money.Currency;
import com.example.demo.currency.CurrencyException;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;

/**
 * Aggregate root for the platform's set of supported currencies.
 *
 * <p>Unlike {@code AppLanguage} — where each language is its own aggregate root — currencies share a
 * <strong>set-wide invariant</strong>: there is at most one base currency, the reference all
 * exchange rates are expressed against. An invariant that spans entities must be guarded inside a
 * single consistency boundary, so the <em>collection</em> is the aggregate root here and the
 * individual {@link AppCurrency} rows are its internal members.
 *
 * <p>This root is deliberately <strong>not</strong> a JPA entity — it has no table of its own. The
 * repository reconstitutes it from the persisted member rows ({@link #reconstitute}); callers mutate
 * it through the behaviour methods (which keep the single-base rule intact); and the repository
 * writes the changed members back. The catalog does <em>not</em> collect domain events itself — each
 * mutation is applied to an {@link AppCurrency}, which registers its own event and has it published
 * by Spring Data when the repository saves it.
 */
public class CurrencyCatalog {

    private final Map<Currency, AppCurrency> members;

    private CurrencyCatalog(Map<Currency, AppCurrency> members) {
        this.members = members;
    }

    /**
     * Rebuilds the catalog from its persisted member rows. Used by the repository adapter.
     *
     * @throws CurrencyException.MultipleBaseCurrencies if the loaded data already violates the
     *                                                  single-base invariant (more than one row
     *                                                  flagged as base) — a sign of corrupt data.
     */
    public static CurrencyCatalog reconstitute(Collection<AppCurrency> members) {
        Map<Currency, AppCurrency> byCode = new EnumMap<>(Currency.class);
        long baseCount = 0;
        for (AppCurrency member : members) {
            byCode.put(member.code(), member);
            if (member.isBase()) {
                baseCount++;
            }
        }
        if (baseCount > 1) {
            throw new CurrencyException.MultipleBaseCurrencies(baseCount);
        }
        return new CurrencyCatalog(byCode);
    }

    /**
     * Registers a currency that is not yet part of the catalog (inactive, non-base, non-sales).
     * No-op if it is already registered.
     */
    public void register(Currency code) {
        if (members.containsKey(code)) {
            return;
        }
        members.put(code, AppCurrency.register(code));
    }

    /**
     * Activates a currency so it can be selected / displayed. Idempotent.
     *
     * @throws IllegalArgumentException                      if the currency is not registered
     * @throws CurrencyException.ExchangeRateRequired        if it has no exchange rate yet (see
     *                                                       {@link AppCurrency#activate()})
     */
    public void activate(Currency code) {
        require(code).activate();
    }

    /**
     * Deactivates a currency, dropping it from sales too (sales requires active). Idempotent.
     *
     * @throws IllegalArgumentException                              if the currency is not registered
     * @throws CurrencyException.BaseCurrencyCannotBeDeactivated     if it is the base currency
     */
    public void deactivate(Currency code) {
        require(code).deactivate();
    }

    /**
     * Marks a currency as client-facing (shown in the public currency switcher). Idempotent.
     *
     * @throws IllegalArgumentException                  if the currency is not registered
     * @throws CurrencyException.CurrencyNotActive       if it is not active
     * @throws CurrencyException.ExchangeRateRequired    if it has no exchange rate
     */
    public void enableForSales(Currency code) {
        require(code).enableForSales();
    }

    /**
     * Restricts a currency to cost/supplier use only (hidden from the public switcher). Idempotent.
     *
     * @throws IllegalArgumentException if the currency is not registered
     */
    public void disableForSales(Currency code) {
        require(code).disableForSales();
    }

    /**
     * Designates {@code code} as the single base currency, demoting whichever currency was base
     * before. Equivalent to {@link #designateBase(Currency, Map)} with no replacement rates.
     */
    public void designateBase(Currency code) {
        designateBase(code, Map.of());
    }

    /**
     * Designates {@code code} as the single base currency, demoting whichever currency was base
     * before and applying {@code replacementRates} — quoted against the <em>new</em> base — in the
     * same operation. Idempotent when {@code code} is already the base (replacement rates are then
     * ignored; use {@link #setExchangeRate} to change rates without re-basing).
     *
     * <p>This is the operation the single-base invariant exists for: it is impossible to end up with
     * two base currencies because the previous base is cleared in the same call, before the new one
     * is assigned.
     *
     * <p>Changing the base invalidates every exchange rate quoted against the old one. A member with
     * a replacement rate swaps straight onto the new quote and keeps its active / sales state — the
     * catalog is never rate-less for it, so pricing continues uninterrupted. A member <em>without</em>
     * a replacement has its rate wiped, which drops it from sales <em>and deactivates it</em> (a
     * currency cannot be active without a rate — see {@link AppCurrency#clearExchangeRate}); an admin
     * must re-enter its rate and re-activate it afterwards. The new base itself self-activates and
     * mints the intrinsic {@code 1} rate to itself ({@link AppCurrency#assignBase}), keeping whatever
     * sales state it had.
     *
     * @param replacementRates rates for the other members against the new base ({@code 1 new-base
     *                         unit = rate units of that currency}); may be empty, never null
     * @throws IllegalArgumentException                    if the currency (or a replacement-rate key)
     *                                                     is not registered, or a rate is invalid
     *                                                     (enforced by the {@link ExchangeRate} VO)
     * @throws CurrencyException.BaseCurrencyRateIsFixed   if {@code replacementRates} contains the new
     *                                                     base itself — its rate is intrinsically 1
     */
    public void designateBase(Currency code, Map<Currency, BigDecimal> replacementRates) {
        AppCurrency target = require(code);
        if (replacementRates.containsKey(code)) {
            throw new CurrencyException.BaseCurrencyRateIsFixed(code);
        }
        replacementRates.keySet().forEach(this::require);
        if (target.isBase()) {
            return;
        }
        Optional<AppCurrency> previous = base();
        Currency previousBase = previous.map(AppCurrency::code).orElse(null);
        previous.ifPresent(AppCurrency::clearBase);

        // Old-base-quoted rates are meaningless now: re-quote members with a replacement against the
        // new base (state intact); wipe the rest (drops sales and deactivates). The target is skipped —
        // assignBase below mints its intrinsic rate.
        for (AppCurrency member : members.values()) {
            if (member.code() == code) {
                continue;
            }
            BigDecimal replacement = replacementRates.get(member.code());
            if (replacement != null) {
                member.assignExchangeRate(ExchangeRate.of(replacement, code));
            } else {
                member.clearExchangeRate();
            }
        }

        // The new base self-activates and mints its own rate (1 to itself).
        target.assignBase(previousBase);
    }

    /**
     * Sets or updates {@code code}'s exchange rate against the <em>current</em> base currency. The
     * base is read from the catalog and stored inside the resulting {@link ExchangeRate} VO, so the
     * rate always records what it was quoted against. Direction: {@code 1 base unit = rateToBase
     * units of this currency} (base EUR, USD rate 1.08 ⇒ 1 EUR = 1.08 USD). Idempotent when the rate
     * is unchanged.
     *
     * @throws IllegalArgumentException                      if the currency is not registered, or the
     *                                                       rate is null / non-positive (enforced by
     *                                                       the {@link ExchangeRate} VO)
     * @throws CurrencyException.NoBaseCurrencyDesignated    if no base currency has been designated yet
     * @throws CurrencyException.BaseCurrencyRateIsFixed     if {@code code} is itself the base (its
     *                                                       rate to base is always 1)
     */
    public void setExchangeRate(Currency code, BigDecimal rateToBase) {
        AppCurrency currency = require(code);
        if (currency.isBase()) {
            throw new CurrencyException.BaseCurrencyRateIsFixed(code);
        }
        AppCurrency baseCurrency = base().orElseThrow(CurrencyException.NoBaseCurrencyDesignated::new);
        currency.assignExchangeRate(ExchangeRate.of(rateToBase, baseCurrency.code()));
    }

    /** The current base currency, or empty if none has been designated yet. */
    public Optional<AppCurrency> base() {
        return members.values().stream().filter(AppCurrency::isBase).findFirst();
    }

    /** Looks up a member by code. */
    public Optional<AppCurrency> find(Currency code) {
        return Optional.ofNullable(members.get(code));
    }

    /** All member rows — used by the repository to persist the catalog's state. */
    public Collection<AppCurrency> members() {
        return Collections.unmodifiableCollection(members.values());
    }

    private AppCurrency require(Currency code) {
        AppCurrency currency = members.get(code);
        if (currency == null) {
            throw new IllegalArgumentException("No currency registered for code " + code);
        }
        return currency;
    }
}