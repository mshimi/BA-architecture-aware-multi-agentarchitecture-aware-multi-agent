package com.example.demo.supplier.internal.domain.supplier;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * The required company profile: a name, a required reservation (booking/contact) email, an optional owner
 * (login account) email, an optional phone and country, and a required description. Validated and
 * normalised on construction; optional fields become {@code null} when blank.
 *
 * <p>The owner email is the partner's pending personal/login account — captured for self-registration;
 * admin-created suppliers leave it empty (admin-controlled, no owner).
 */
@Embeddable
public record CompanyProfile(
        @Column(name = "company_name", nullable = false, length = 200) String companyName,
        @Column(name = "reservation_email", nullable = false, length = 254) String reservationEmail,
        @Column(name = "owner_email", length = 254) String ownerEmail,
        @Column(name = "phone", length = 32) String phone,
        @Column(name = "country", length = 2) String country,
        @Column(name = "description", nullable = false, length = 2000) String description) {

    private static final int NAME_MAX = 200;
    private static final int DESCRIPTION_MAX = 2000;
    private static final int EMAIL_MAX = 254;
    private static final int PHONE_MAX = 32;
    private static final int PHONE_MIN_DIGITS = 6;

    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final Pattern PHONE = Pattern.compile("^\\+?[0-9 ()\\-]+$");
    private static final Pattern COUNTRY = Pattern.compile("^[A-Z]{2}$");

    public CompanyProfile {
        companyName = requireText(companyName, NAME_MAX, "companyName");
        reservationEmail = requireEmail(reservationEmail);
        ownerEmail = optionalEmail(ownerEmail);
        phone = optionalPhone(phone);
        country = optionalCountry(country);
        description = requireText(description, DESCRIPTION_MAX, "description");
    }

    private static String requireText(String value, int max, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " is required");
        }
        String trimmed = value.trim();
        if (trimmed.length() > max) {
            throw new IllegalArgumentException(field + " must be at most " + max + " characters");
        }
        return trimmed;
    }

    private static String requireEmail(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("reservationEmail is required");
        }
        return normaliseEmail(raw);
    }

    private static String optionalEmail(String raw) {
        return raw == null || raw.isBlank() ? null : normaliseEmail(raw);
    }

    private static String normaliseEmail(String raw) {
        String value = raw.trim().toLowerCase(Locale.ROOT);
        if (value.length() > EMAIL_MAX || !EMAIL.matcher(value).matches()) {
            throw new IllegalArgumentException("invalid email address: " + raw);
        }
        return value;
    }

    private static String optionalPhone(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String value = raw.trim();
        if (value.length() > PHONE_MAX || !PHONE.matcher(value).matches()
                || value.chars().filter(Character::isDigit).count() < PHONE_MIN_DIGITS) {
            throw new IllegalArgumentException("invalid phone number: " + raw);
        }
        return value;
    }

    private static String optionalCountry(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String value = raw.trim().toUpperCase(Locale.ROOT);
        if (!COUNTRY.matcher(value).matches()) {
            throw new IllegalArgumentException("country must be an ISO 3166-1 alpha-2 code: " + raw);
        }
        return value;
    }
}
