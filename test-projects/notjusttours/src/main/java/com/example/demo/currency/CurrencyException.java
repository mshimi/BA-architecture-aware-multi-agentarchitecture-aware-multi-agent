package com.example.demo.currency;

import com.example.demo.shared.domain.money.Currency;

/**
 * Sealed hierarchy of currency domain-rule violations — the typed replacement for the bare
 * {@link IllegalStateException}s the aggregate used to throw.
 *
 * <p>An abstract sealed <em>class</em> extending {@link RuntimeException} rather than an interface:
 * that keeps the closed set exhaustively {@code switch}able <strong>and</strong> lets error handlers
 * catch (or declare in {@code @ExceptionHandler}) the single supertype instead of hand-maintaining a
 * list of every variant — a list the compiler would never check, unlike the switch. The permitted
 * variants are nested below, so the {@code permits} clause is inferred.
 */
public abstract sealed class CurrencyException extends RuntimeException {

    private CurrencyException(String message) {
        super(message);
    }

    /** A currency cannot be activated or sold without an exchange rate to convert against. */
    public static final class ExchangeRateRequired extends CurrencyException {
        public ExchangeRateRequired(Currency currency) {
            super("Currency " + currency + " has no exchange rate");
        }
    }

    /** The base currency cannot be deactivated. */
    public static final class BaseCurrencyCannotBeDeactivated extends CurrencyException {
        public BaseCurrencyCannotBeDeactivated(Currency currency) {
            super("Cannot deactivate base currency " + currency);
        }
    }

    /** A currency must be active before it can be enabled for sales. */
    public static final class CurrencyNotActive extends CurrencyException {
        public CurrencyNotActive(Currency currency) {
            super("Cannot enable sales for inactive currency " + currency);
        }
    }

    /** The base currency's rate to itself is always 1, so an explicit rate cannot be set on it. */
    public static final class BaseCurrencyRateIsFixed extends CurrencyException {
        public BaseCurrencyRateIsFixed(Currency currency) {
            super("Currency " + currency + " is the base currency; its rate to base is always 1");
        }
    }

    /** A rate cannot be quoted until a base currency exists to quote it against. */
    public static final class NoBaseCurrencyDesignated extends CurrencyException {
        public NoBaseCurrencyDesignated() {
            super("Cannot set an exchange rate before a base currency is designated");
        }
    }

    /** Corrupt data: more than one currency is flagged as base. */
    public static final class MultipleBaseCurrencies extends CurrencyException {
        public MultipleBaseCurrencies(long count) {
            super("Currency data is corrupt: " + count + " base currencies found, expected at most one");
        }
    }
}
