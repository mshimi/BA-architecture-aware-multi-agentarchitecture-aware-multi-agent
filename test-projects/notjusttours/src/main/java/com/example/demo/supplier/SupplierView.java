package com.example.demo.supplier;

import com.example.demo.shared.domain.money.Currency;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Read model for the {@code Supplier} aggregate, as a sealed interface over its two shapes: a lightweight
 * {@link Summary} (admin list / pickers) and the full {@link Detail} (the detail page). Both expose the
 * common accessors. Payout IBANs are exposed only in their masked form.
 */
public sealed interface SupplierView permits SupplierView.Summary, SupplierView.Detail {

    UUID id();

    String slug();

    String companyName();

    SupplierStatus status();

    boolean validated();

    /** Lightweight projection for the admin table and pickers. */
    record Summary(
            UUID id,
            String slug,
            String companyName,
            String country,
            UUID logoImageId,
            SupplierStatus status,
            boolean validated,
            Set<ServiceType> services) implements SupplierView {
    }

    /** Full projection for the detail page. */
    record Detail(
            UUID id,
            String slug,
            String companyName,
            String reservationEmail,
            String ownerEmail,
            String phone,
            String country,
            String description,
            boolean validated,
            Instant validatedAt,
            String validatedBy,
            SupplierStatus status,
            String suspensionNote,
            SignupFlow signupFlow,
            Set<ServiceType> services,
            List<PayoutView> payouts,
            String vatNumber,
            String registrationNumber,
            AddressView address,
            String websiteUrl,
            UUID logoImageId,
            Instant createdAt,
            Instant updatedAt,
            String createdBy) implements SupplierView {
    }

    /** A payout account as shown to admins — the IBAN is masked ({@code DE89****3000}). */
    record PayoutView(
            String accountHolderName,
            String ibanMasked,
            String bicSwift,
            String bankName,
            String bankCountry,
            Currency currency) {
    }

    /** A postal address in the detail view. */
    record AddressView(String line1, String line2, String city, String postalCode) {
    }
}
