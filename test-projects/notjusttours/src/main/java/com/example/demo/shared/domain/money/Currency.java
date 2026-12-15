package com.example.demo.shared.domain.money;

/**
 * Supported currencies, identified by ISO 4217 code.
 *
 * <p>A shared-kernel value type: the closed set of currencies the platform deals in, together with their
 * display metadata. It lives in {@code shared} so any module ({@code currency}, {@code catalog}, …) can
 * reference it without coupling. The {@code currency} module owns the <em>runtime configuration</em> of these
 * currencies (which are sales-active, exchange rates); this enum is only the vocabulary.
 */
public enum Currency {

    USD("$", SymbolPosition.BEFORE, 2),
    EUR("€", SymbolPosition.BEFORE, 2),
    GBP("£", SymbolPosition.BEFORE, 2),
    EGP("E£", SymbolPosition.BEFORE, 2);


    private final String symbol;
    private final SymbolPosition symbolPosition;
    private final int fractionDigits;

    Currency(String symbol, SymbolPosition symbolPosition, int fractionDigits) {
        this.symbol = symbol;
        this.symbolPosition = symbolPosition;
        this.fractionDigits = fractionDigits;
    }

    /** ISO 4217 currency code, e.g. {@code "USD"} — same as {@link #name()}. */
    public String code() {
        return name();
    }

    /** Display symbol, e.g. {@code "$"} or {@code "€"}. */
    public String symbol() {
        return symbol;
    }

    /** Whether the symbol is placed before or after the amount. */
    public SymbolPosition symbolPosition() {
        return symbolPosition;
    }

    /** Number of decimal places used when formatting amounts. */
    public int fractionDigits() {
        return fractionDigits;
    }

    /**
     * Resolves a {@link Currency} from its ISO code (case-insensitive).
     *
     * @throws IllegalArgumentException if no currency matches the given code
     */
    public static Currency fromCode(String code) {
        for (Currency currency : values()) {
            if (currency.name().equalsIgnoreCase(code)) {
                return currency;
            }
        }
        throw new IllegalArgumentException("Unsupported currency code: " + code);
    }

    /** Where a currency symbol sits relative to the amount. */
    public enum SymbolPosition {
        BEFORE,
        AFTER
    }
}