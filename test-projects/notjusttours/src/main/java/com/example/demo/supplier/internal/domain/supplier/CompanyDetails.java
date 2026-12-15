package com.example.demo.supplier.internal.domain.supplier;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Embedded;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * The optional company detail set (tax / registration / address / website / logo). A fresh supplier starts
 * {@link #EMPTY}. Optional text fields are normalised to {@code null} when blank. The logo is a loose
 * reference ({@code logoImageId}) into the {@code media} module (served via {@code /api/media/{id}}); it is
 * managed by its own upload/remove flow, not by a wholesale details replacement — use
 * {@link #withLogoImageId(UUID)} to carry it across a details edit.
 */
@Embeddable
public record CompanyDetails(
        @Column(name = "vat_number", length = 100) String vatNumber,
        @Column(name = "registration_number", length = 100) String registrationNumber,
        @Embedded Address address,
        @Column(name = "website_url", length = 500) String websiteURL,
        @Column(name = "logo_image_id") UUID logoImageId) {

    /** The no-details starting point. */
    public static final CompanyDetails EMPTY = new CompanyDetails(null, null, Address.EMPTY, null, null);

    private static final int FIELD_MAX = 100;
    private static final int URL_MAX = 500;
    private static final Pattern WEBSITE = Pattern.compile("^https?://\\S+$");

    public CompanyDetails {
        vatNumber = trimToLimit(vatNumber, FIELD_MAX, "vatNumber");
        registrationNumber = trimToLimit(registrationNumber, FIELD_MAX, "registrationNumber");
        address = address == null ? Address.EMPTY : address;
        websiteURL = website(websiteURL);
    }

    /** A copy with the logo reference set (or cleared when {@code null}). */
    public CompanyDetails withLogoImageId(UUID logoImageId) {
        return new CompanyDetails(vatNumber, registrationNumber, address, websiteURL, logoImageId);
    }

    public boolean isEmpty() {
        return vatNumber == null && registrationNumber == null && address.isEmpty()
                && websiteURL == null && logoImageId == null;
    }

    private static String trimToLimit(String value, int max, String field) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.length() > max) {
            throw new IllegalArgumentException(field + " must be at most " + max + " characters");
        }
        return trimmed;
    }

    private static String website(String value) {
        String url = trimToLimit(value, URL_MAX, "websiteURL");
        if (url != null && !WEBSITE.matcher(url).matches()) {
            throw new IllegalArgumentException("websiteURL must be an http(s) URL: " + value);
        }
        return url;
    }
}
