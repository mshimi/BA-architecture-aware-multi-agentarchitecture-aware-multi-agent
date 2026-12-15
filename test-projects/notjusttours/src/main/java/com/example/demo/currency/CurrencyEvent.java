package com.example.demo.currency;

import com.example.demo.shared.domain.money.Currency;
import java.math.BigDecimal;
import java.time.Instant;

/**
 * Domain events emitted by the {@code CurrencyCatalog} aggregate. Part of the {@code currency}
 * module's public API (module root, not {@code internal}) so other modules may react to them via
 * {@code @ApplicationModuleListener}.
 *
 * <p>Ported from the Go {@code currency} module, which publishes {@code "CurrencyActivated"},
 * {@code "CurrencyDeactivated"} and {@code "ExchangeRateUpdated"} on its event bus. Because the
 * catalog is a non-persistent aggregate root, these events are not auto-published by Spring Data;
 * the catalog collects them and the repository publishes them on save.
 *
 * <p>Sealed: the set of currency lifecycle events is closed, so consumers can exhaustively
 * {@code switch} over them.
 */
public sealed interface CurrencyEvent {

    /** The currency the event concerns. */
    Currency currency();

    /** When the event occurred. */
    Instant occurredAt();

    /**
     * A new currency was registered (inactive and non-sales until explicitly activated). Carries no
     * audit actor on purpose: currency registration records none (see the admin controller's
     * documented no-principal decision), and a field that is always {@code null} would only mislead
     * consumers.
     */
    record Registered(Currency currency, Instant occurredAt) implements CurrencyEvent {
        public Registered(Currency currency) {
            this(currency, Instant.now());
        }
    }

    /** The currency was activated (eligible to be selected / displayed). */
    record Activated(Currency currency, Instant occurredAt) implements CurrencyEvent {
        public Activated(Currency currency) {
            this(currency, Instant.now());
        }
    }

    /** The currency was deactivated. */
    record Deactivated(Currency currency, Instant occurredAt) implements CurrencyEvent {
        public Deactivated(Currency currency) {
            this(currency, Instant.now());
        }
    }

    /** The currency became client-facing (shown in the public currency switcher). */
    record EnabledForSales(Currency currency, Instant occurredAt) implements CurrencyEvent {
        public EnabledForSales(Currency currency) {
            this(currency, Instant.now());
        }
    }

    /** The currency was restricted to cost/supplier use only (hidden from the public switcher). */
    record DisabledForSales(Currency currency, Instant occurredAt) implements CurrencyEvent {
        public DisabledForSales(Currency currency) {
            this(currency, Instant.now());
        }
    }

    /**
     * The base currency changed. Exchange rates are expressed against the base, so consumers
     * (pricing, finance, ...) typically need to react.
     *
     * @param currency     the new base currency (also reported by {@link #currency()})
     * @param previousBase the currency that was demoted, or {@code null} if there was no base yet
     */
    record BaseChanged(Currency currency, Currency previousBase, Instant occurredAt) implements CurrencyEvent {
        public BaseChanged(Currency currency, Currency previousBase) {
            this(currency, previousBase, Instant.now());
        }
    }

    /**
     * The currency's exchange rate to the base was set or updated (Go {@code "ExchangeRateUpdated"}).
     *
     * @param currency     the currency whose rate changed
     * @param rateToBase   the new rate — {@code 1 unit of baseCurrency = rateToBase units of
     *                     currency} (base EUR, USD rate 1.08 ⇒ 1 EUR = 1.08 USD)
     * @param baseCurrency the base the rate is quoted against
     */
    record ExchangeRateUpdated(Currency currency, BigDecimal rateToBase, Currency baseCurrency, Instant occurredAt)
            implements CurrencyEvent {
        public ExchangeRateUpdated(Currency currency, BigDecimal rateToBase, Currency baseCurrency) {
            this(currency, rateToBase, baseCurrency, Instant.now());
        }
    }
}