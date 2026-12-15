package com.example.demo.customer.internal.web.customer;

import com.example.demo.customer.internal.application.UpdateCustomerProfileUseCase;
import com.example.demo.customer.internal.domain.profile.CustomerProfileRepository;
import com.example.demo.customer.internal.web.customer.views.CustomerProfileView;
import com.example.demo.customer.internal.web.inputs.ChangeEmailRequest;
import com.example.demo.customer.internal.web.inputs.UpdateCommunicationsRequest;
import com.example.demo.customer.internal.web.inputs.UpdateContactRequest;
import com.example.demo.customer.internal.web.inputs.UpdateIdentityRequest;
import com.example.demo.customer.internal.web.inputs.UpdateTravelPreferencesRequest;
import com.example.demo.shared.web.CurrentCustomer;
import com.example.demo.shared.web.ApiProblem;
import com.example.demo.shared.web.CustomerPrincipal;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.transaction.annotation.Transactional;

/**
 * The signed-in customer's own profile ({@code /api/customer}, ROLE_CUSTOMER via the global customer rule).
 *
 * <p>One read that answers the whole profile page — identity, contact, locale, communication settings, travel
 * preferences, and what the customer is allowed to change — so the page does not assemble itself from four
 * endpoints and three round trips.
 *
 * <p>The profile served is always the caller's. The id comes from the principal and no endpoint here accepts
 * one, so there is no parameter through which a customer could read somebody else's.
 *
 * <p>Uses {@code shared}'s {@link CurrentCustomer}, not {@code security}'s: {@code security} reads this module
 * for the session response's locale block, so importing it back here would be a module cycle that
 * {@code ModularityTests} fails on. The two annotations read the same token claims.
 *
 * <p>Writes live beside this in {@code CustomerPreferencesController}.
 */
@RestController
@RequestMapping("/api/customer")
class CustomerController {

    private final CustomerProfileRepository profiles;
    private final CustomerProfileMapper mapper;
    private final UpdateCustomerProfileUseCase updates;
    private final com.example.demo.iam.UserStateManagementUseCase userState;

    CustomerController(CustomerProfileRepository profiles, CustomerProfileMapper mapper,
            UpdateCustomerProfileUseCase updates, com.example.demo.iam.UserStateManagementUseCase userState) {
        this.profiles = profiles;
        this.mapper = mapper;
        this.updates = updates;
        this.userState = userState;
    }

    /**
     * Everything the profile page renders.
     *
     * <p>A customer with no profile row is a real, if rare, case: provisioning runs asynchronously off
     * {@code IamEvent.UserRegistered}, so a page loaded in the moment between registering and the listener
     * committing finds nothing. That answers {@code 404} rather than a fabricated empty profile — the client
     * can retry, whereas a blank profile would look like real data and invite the customer to "fix" fields
     * that were never theirs.
     */
    @GetMapping("/profile")
    @Transactional(readOnly = true)
    CustomerProfileView profile(@CurrentCustomer CustomerPrincipal customer) {
        return profiles.findById(customer.id())
                .map(mapper::toView)
                .orElseThrow(() -> new ProfileNotProvisioned(customer.id()));
    }

    // ── edits, one per block of the page ────────────────────────────────────────────────────────────
    //
    // Each PATCH replaces its block: every field of the group is sent, and an omitted optional field clears
    // the stored value. Plain JSON cannot tell "field omitted" from "field set to null", so a merge would
    // have to guess — and the guess would silently discard a customer clearing a field. Replacing is what a
    // settings form does anyway.

    /** Name and personal details — the name this customer travels under, not their account. */
    @PatchMapping("/profile/identity")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void updateIdentity(@CurrentCustomer CustomerPrincipal customer,
            @Valid @RequestBody UpdateIdentityRequest request) {
        updates.updateIdentity(customer.id(), request.firstName(), request.lastName(),
                request.nationality(), request.birthdate());
    }

    /**
     * The address the customer is written to.
     *
     * <p>Its own endpoint because it is its own decision: an email + password account cannot change it — that
     * address is the sign-in identifier — and the aggregate refuses. Read {@code capabilities.canChangeEmail}
     * to know whether to offer it; a refusal here is {@code 409}, not a validation error, because the body
     * was fine and the account simply is not eligible.
     */
    @PatchMapping("/profile/email")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void changeEmail(@CurrentCustomer CustomerPrincipal customer,
            @Valid @RequestBody ChangeEmailRequest request) {
        updates.changeEmail(customer.id(), request.email());
    }

    /** The numbers they can be reached on. Which channels are allowed is the communications patch. */
    @PatchMapping("/profile/contact")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void updateContact(@CurrentCustomer CustomerPrincipal customer,
            @Valid @RequestBody UpdateContactRequest request) {
        updates.updateContact(customer.id(), request.phone(), request.whatsappSameAsPhone(),
                request.whatsappNumber());
    }

    /**
     * What they want to receive and how.
     *
     * <p>Enabling a marketing category with no standing consent is answered as a {@code 400} naming the
     * categories refused — the aggregate would otherwise drop them silently and report success, telling the
     * customer they are subscribed to something we will never send.
     */
    @PatchMapping("/profile/communications")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void updateCommunications(@CurrentCustomer CustomerPrincipal customer,
            @Valid @RequestBody UpdateCommunicationsRequest request) {
        updates.updateCommunications(customer.id(), request.categories(), request.channels());
    }

    /** What they do, and what a supplier must know before taking them out. */
    @PatchMapping("/profile/travel")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void updateTravel(@CurrentCustomer CustomerPrincipal customer,
            @Valid @RequestBody UpdateTravelPreferencesRequest request) {
        updates.updateTravelPreferences(customer.id(), request.toPreferences());
    }

    /**
     * Grant or withdraw the standing marketing consent — the act the consent record exists to evidence,
     * deliberately its own endpoint rather than a field on the communications PATCH: withdrawing silences
     * every marketing category at once, and granting opts them into nothing by itself. Idempotent (a
     * re-grant refreshes the record; withdrawing a never-given consent is a no-op).
     */
    @PutMapping("/profile/marketing-consent")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void setMarketingConsent(@CurrentCustomer CustomerPrincipal customer,
            @Valid @RequestBody MarketingConsentRequest request) {
        updates.setMarketingConsent(customer.id(), request.granted(),
                com.example.demo.customer.internal.domain.profile.ConsentSource.PROFILE_SETTINGS);
    }

    /** @param granted true = consent to marketing (recorded with source PROFILE_SETTINGS), false = withdraw. */
    record MarketingConsentRequest(@jakarta.validation.constraints.NotNull Boolean granted) {
    }

    /**
     * The customer erases their own account (GDPR): iam tombstones the row (email freed, name blanked,
     * credential scrubbed, sessions ended) and {@code UserDeleted} fans out so every module erases ITS copy —
     * the customer profile, support-ticket identity, analytics attribution. Bookings and money records keep
     * their ids; an id names nobody once every module has erased around it. A repeat call answers {@code 409}
     * via this controller's {@code IllegalStateException} mapping — DELETED is terminal.
     */
    @org.springframework.web.bind.annotation.DeleteMapping("/account")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deleteAccount(@CurrentCustomer CustomerPrincipal customer) {
        userState.execute(new com.example.demo.iam.UserStateManagementUseCase.Delete(customer.id()))
                .fold(ok -> null, error -> {
                    // The only failure shape is UserNotFound — a principal whose row is gone entirely.
                    throw new ProfileNotProvisioned(customer.id());
                });
    }

    // ── error mapping ───────────────────────────────────────────────────────────────────────────────

    /** Not provisioned yet — the caller should retry, so say so rather than inventing an empty profile. */
    @ExceptionHandler(ProfileNotProvisioned.class)
    ResponseEntity<ProblemDetail> notProvisioned(ProfileNotProvisioned ex) {
        return ApiProblem.response(HttpStatus.NOT_FOUND, "NOT_FOUND", ex.getMessage());
    }

    /**
     * A domain guard refused — an email + password account trying to change its address. The request was
     * well-formed; the account is not eligible, which is a conflict rather than bad input.
     */
    @ExceptionHandler(IllegalStateException.class)
    ResponseEntity<ProblemDetail> conflict(IllegalStateException ex) {
        return ApiProblem.response(HttpStatus.CONFLICT, "CONFLICT", ex.getMessage());
    }

    /** Raised only for the window between an account being registered and its profile listener committing. */
    static final class ProfileNotProvisioned extends RuntimeException {
        ProfileNotProvisioned(UUID customerId) {
            super("No customer profile " + customerId);
        }
    }
}
