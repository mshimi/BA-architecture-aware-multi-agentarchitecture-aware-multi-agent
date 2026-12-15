package com.example.demo.supplier;

import com.example.demo.shared.domain.money.Currency;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;
import org.springframework.web.multipart.MultipartFile;

/**
 * The single write API for the {@code Supplier} aggregate. Admins register suppliers (which start
 * {@link SupplierStatus#ACTIVE} but not validated), edit the company profile/details (wholesale replacement
 * of each value object), manage the offered {@link ServiceType services} and per-currency payout accounts,
 * drive the validation + operational lifecycle, and manage the logo (the app's media flow: upload returns a
 * media id, replace/remove asks the media module to delete the old one).
 *
 * <p>Self-registration (a supplier creating itself via the public portal, starting in
 * {@link SupplierStatus#DRAFT}) is not part of this admin API.
 */
public interface SupplierUseCase {

    /** Register a new (admin-created, active, not-yet-validated) supplier; optional logo uploaded if present. */
    UUID register(Register command);

    /** Replace the company profile (name / emails / phone / country / description). */
    void updateProfile(UpdateProfile command);

    /** Replace the company details (tax / registration / address / website); the logo is preserved. */
    void updateDetails(UpdateDetails command);

    /** Assign a service (idempotent). */
    void assignService(AssignService command);

    /** Remove a service (a validated supplier may not drop its last). */
    void removeService(RemoveService command);

    /** Assign or replace (by currency) a payout account. */
    void assignPayout(AssignPayout command);

    /** Remove the payout account for a currency. */
    void removePayout(RemovePayout command);

    /** Admin-validate the supplier (requires at least one service). */
    void validate(Validate command);

    /** Clear the supplier's validation. */
    void invalidate(Invalidate command);

    /** Switch the supplier on (to active). */
    void activate(Activate command);

    /** Put the supplier on hold with a required reason note. */
    void suspend(Suspend command);

    /** Switch the supplier off. */
    void deactivate(Deactivate command);

    /** Upload a new logo and set it (deleting the previous one, if any). */
    void setLogo(SetLogo command);

    /** Remove the logo (and ask the media module to delete it). */
    void removeLogo(RemoveLogo command);

    record Register(
            @NotBlank String companyName,
            @NotBlank String reservationEmail,
            String ownerEmail,
            String phone,
            String country,
            @NotBlank String description,
            MultipartFile image,
            String createdBy) {
    }

    record UpdateProfile(
            @NotNull UUID id,
            @NotBlank String companyName,
            @NotBlank String reservationEmail,
            String ownerEmail,
            String phone,
            String country,
            @NotBlank String description) {
    }

    record UpdateDetails(
            @NotNull UUID id,
            String vatNumber,
            String registrationNumber,
            String addressLine1,
            String addressLine2,
            String city,
            String postalCode,
            String websiteURL) {
    }

    record AssignService(@NotNull UUID id, @NotNull ServiceType service) {
    }

    record RemoveService(@NotNull UUID id, @NotNull ServiceType service) {
    }

    record AssignPayout(
            @NotNull UUID id,
            @NotBlank String accountHolderName,
            @NotBlank String iban,
            @NotBlank String bicSwift,
            String bankName,
            @NotBlank String bankCountry,
            @NotNull Currency currency) {
    }

    record RemovePayout(@NotNull UUID id, @NotNull Currency currency) {
    }

    record Validate(@NotNull UUID id, String validatedBy) {
    }

    record Invalidate(@NotNull UUID id) {
    }

    record Activate(@NotNull UUID id) {
    }

    record Suspend(@NotNull UUID id, @NotBlank String note) {
    }

    record Deactivate(@NotNull UUID id) {
    }

    record SetLogo(@NotNull UUID id, @NotNull MultipartFile image) {
    }

    record RemoveLogo(@NotNull UUID id) {
    }
}
