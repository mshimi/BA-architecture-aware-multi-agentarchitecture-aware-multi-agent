package com.example.demo.supplier.internal.domain.supplier;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

/**
 * The optional postal address within {@link CompanyDetails}. Every field is optional; blank inputs are
 * normalised to {@code null}.
 */
@Embeddable
public record Address(
        @Column(name = "address_line1") String line1,
        @Column(name = "address_line2") String line2,
        @Column(name = "address_city") String city,
        @Column(name = "address_postal_code") String postalCode) {

    /** The no-address starting point. */
    public static final Address EMPTY = new Address(null, null, null, null);

    public Address {
        line1 = blankToNull(line1);
        line2 = blankToNull(line2);
        city = blankToNull(city);
        postalCode = blankToNull(postalCode);
    }

    public boolean isEmpty() {
        return line1 == null && line2 == null && city == null && postalCode == null;
    }

    static String blankToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
