package com.example.demo.supplier.internal.domain.supplier;

import com.example.demo.shared.domain.money.Currency;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * A single bank account for manual payouts in one {@link Currency}. The IBAN is normalised (spaces
 * stripped, upper-cased) and structurally validated; it is sensitive, so call {@link #ibanMasked()} for
 * display/logging and only read the stored value where the raw IBAN is genuinely needed.
 */
@Embeddable
public record PayoutDetails(
        @Column(name = "account_holder_name", nullable = false) String accountHolderName,
        @Column(name = "iban", nullable = false) String iban,
        @Column(name = "bic_swift", nullable = false) String bicSwift,
        @Column(name = "bank_name") String bankName,
        @Column(name = "bank_country", nullable = false, length = 2) String bankCountry,
        @Enumerated(EnumType.STRING) @Column(name = "currency", nullable = false) Currency currency) {

    private static final Pattern IBAN = Pattern.compile("^[A-Z]{2}[0-9]{2}[A-Z0-9]{1,30}$");
    private static final Pattern COUNTRY = Pattern.compile("^[A-Z]{2}$");

    public PayoutDetails {
        accountHolderName = require(accountHolderName, "accountHolderName");
        iban = normaliseIban(iban);
        bicSwift = require(bicSwift, "bicSwift");
        bankName = Address.blankToNull(bankName);
        bankCountry = country(bankCountry);
        Objects.requireNonNull(currency, "currency is required");
    }

    /** A redacted form ("DE89****3000"), safe for display and logs. */
    public String ibanMasked() {
        if (iban.length() <= 8) {
            return "****";
        }
        return iban.substring(0, 4) + "****" + iban.substring(iban.length() - 4);
    }

    private static String require(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " is required");
        }
        return value.trim();
    }

    private static String normaliseIban(String raw) {
        if (raw == null) {
            throw new IllegalArgumentException("iban is required");
        }
        String value = raw.replace(" ", "").trim().toUpperCase(Locale.ROOT);
        if (!IBAN.matcher(value).matches()) {
            throw new IllegalArgumentException("not a structurally valid IBAN");
        }
        return value;
    }

    private static String country(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("bankCountry is required");
        }
        String value = raw.trim().toUpperCase(Locale.ROOT);
        if (!COUNTRY.matcher(value).matches()) {
            throw new IllegalArgumentException("bankCountry must be an ISO 3166-1 alpha-2 code: " + raw);
        }
        return value;
    }
}
