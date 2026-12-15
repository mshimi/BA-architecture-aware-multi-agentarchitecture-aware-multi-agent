package com.example.demo.customer.internal.application;

import com.example.demo.customer.ContactChannel;
import com.example.demo.customer.MessageCategory;
import com.example.demo.customer.internal.domain.profile.CommunicationPreferences;
import com.example.demo.customer.internal.domain.profile.ContactDetails;
import com.example.demo.customer.internal.domain.profile.CustomerProfile;
import com.example.demo.customer.internal.domain.profile.CustomerProfileRepository;
import com.example.demo.customer.internal.domain.profile.TravelPreferences;
import com.example.demo.shared.annotations.UseCase;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * The edits a customer makes to their own profile, one method per block of the profile page.
 *
 * <p>Grouped into one use case rather than four because they share the only rule that matters here: the
 * profile is loaded by the authenticated customer's id and a missing one is refused, never provisioned. Four
 * classes would be four chances to forget that, for four methods whose bodies are otherwise two lines.
 *
 * <p>Each method <strong>replaces its block</strong>. Partial merging is deliberately not attempted: plain
 * JSON cannot distinguish "field omitted" from "field set to null", so a merge would have to guess, and the
 * guess would silently discard a customer's attempt to clear a field. Replacing is the semantics a settings
 * form already has.
 */
@UseCase
public class UpdateCustomerProfileUseCase {

    private final CustomerProfileRepository profiles;

    UpdateCustomerProfileUseCase(CustomerProfileRepository profiles) {
        this.profiles = profiles;
    }

    /** Name and personal details — the travel identity, not the account. */
    @Transactional
    public void updateIdentity(UUID customerId, String firstName, String lastName, String nationality,
            LocalDate birthdate) {
        CustomerProfile profile = owned(customerId);
        profile.updateIdentity(firstName, lastName, nationality, birthdate);
        profiles.save(profile);
    }

    /**
     * Change the address the customer is written to. The rule about <em>who</em> may is the aggregate's
     * ({@code CustomerProfile.changeEmail}) — an email + password account is refused there, so no caller can
     * route around it by reaching this method directly.
     */
    @Transactional
    public void changeEmail(UUID customerId, String email) {
        CustomerProfile profile = owned(customerId);
        profile.changeEmail(email);
        profiles.save(profile);
    }

    /** The numbers they can be reached on. */
    @Transactional
    public void updateContact(UUID customerId, String phone, boolean whatsappSameAsPhone, String whatsappNumber) {
        CustomerProfile profile = owned(customerId);
        profile.updateContact(new ContactDetails(phone, whatsappSameAsPhone, whatsappNumber));
        profiles.save(profile);
    }

    /**
     * What they want to receive and how.
     *
     * <p>The marketing consent is carried over untouched: this is a subscription change, not a consent one.
     * Granting or withdrawing permission is {@link #setMarketingConsent} — a separate act with its own
     * evidence, which a settings form must not be able to perform as a side effect of ticking a box.
     */
    @Transactional
    public void updateCommunications(UUID customerId, Set<MessageCategory> categories,
            List<ContactChannel> channels) {
        CustomerProfile profile = owned(customerId);
        CommunicationPreferences current = profile.communications();
        requireConsentFor(categories, current);
        profile.updateCommunications(new CommunicationPreferences(
                true, // booking updates are not a preference
                categories.contains(MessageCategory.TRIP_REMINDERS),
                categories.contains(MessageCategory.REVIEW_REQUESTS),
                categories.contains(MessageCategory.PROMOTIONS),
                categories.contains(MessageCategory.NEWSLETTER),
                categories.contains(MessageCategory.ABANDONED_CART),
                channels,
                current.marketingConsent()));
        profiles.save(profile);
    }

    /**
     * Refuse a marketing category the customer has no standing consent for, rather than letting the aggregate
     * drop it silently and reporting success. The customer would otherwise be told they are subscribed to
     * something we will never send them.
     */
    private static void requireConsentFor(Set<MessageCategory> categories, CommunicationPreferences current) {
        if (current.marketingConsent().standing()) {
            return;
        }
        List<MessageCategory> refused = categories.stream().filter(MessageCategory::consentRequired).toList();
        if (!refused.isEmpty()) {
            throw new IllegalArgumentException(
                    "these need a standing marketing consent first: " + refused);
        }
    }

    /** What they do and what a supplier must know before taking them out. */
    @Transactional
    public void updateTravelPreferences(UUID customerId, TravelPreferences preferences) {
        CustomerProfile profile = owned(customerId);
        profile.updateTravelPreferences(preferences);
        profiles.save(profile);
    }

    /**
     * Grant or withdraw permission to be marketed to. Separate from {@link #updateCommunications} because it
     * is the act the consent record exists to evidence — withdrawing silences every marketing category at
     * once, and granting opts them into nothing by itself.
     */
    @Transactional
    public void setMarketingConsent(UUID customerId, boolean granted,
            com.example.demo.customer.internal.domain.profile.ConsentSource source) {
        CustomerProfile profile = owned(customerId);
        if (granted) {
            profile.consentToMarketing(source);
        } else {
            profile.withdrawMarketingConsent();
        }
        profiles.save(profile);
    }

    /**
     * The caller's own profile. A missing one is refused rather than created: provisioning belongs to the
     * registration listener, and minting profiles here would let any authenticated id conjure one.
     */
    private CustomerProfile owned(UUID customerId) {
        return profiles.findById(customerId)
                .orElseThrow(() -> new IllegalArgumentException("No customer profile " + customerId));
    }
}
