package com.example.demo.customer.internal.application;

import com.example.demo.shared.domain.money.Currency;
import com.example.demo.customer.internal.domain.profile.CustomerProfile;
import com.example.demo.customer.internal.domain.profile.CustomerProfileRepository;
import com.example.demo.iam.CustomerRegistrationGuard;
import com.example.demo.iam.IamEvent;
import com.example.demo.iam.Role;
import com.example.demo.language.Language;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * Provisions a {@link CustomerProfile} when a new customer account is registered. Reacts to the {@code iam}
 * module's {@link IamEvent.UserRegistered} — runs asynchronously in its own transaction after the
 * registration commits, so the two modules stay decoupled.
 *
 * <p>The new profile is seeded with everything the registration knew: the account's email and name, how they
 * signed up ({@code SignupSource}), and the storefront locale they were browsing in. All of it rides this one
 * event, so the profile is complete from the very first request and this module never has to call {@code iam}
 * to name a customer in its own reads. {@code iam} stays the source of truth for identity — these are copies.
 *
 * <p>Only customer accounts get a profile (suppliers/admins don't); the create is idempotent, so an event
 * redelivery never produces a duplicate. The IAM account stays locked until provisioning commits,
 * preventing a delayed registration event from recreating a profile after account deletion.
 */
@Component
class CustomerRegistrationListener {

    private final CustomerProfileRepository profiles;
    private final CustomerRegistrationGuard registrationGuard;

    CustomerRegistrationListener(CustomerProfileRepository profiles,
                                 CustomerRegistrationGuard registrationGuard) {
        this.profiles = profiles;
        this.registrationGuard = registrationGuard;
    }

    @ApplicationModuleListener
    void on(IamEvent.UserRegistered event) {
        if (event.role() != Role.CUSTOMER) {
            return;
        }
        if (!registrationGuard.lockExistingCustomer(event.userId())) {
            return;
        }
        if (profiles.findById(event.userId()).isPresent()) {
            return;
        }
        CustomerProfile profile = CustomerProfile.createFor(event.userId());
        profile.recordAccountDetails(
                event.email() == null ? null : event.email().value(),
                event.firstName(), event.lastName(), event.signupSource());
        Language language = event.preferredLanguage();
        if (language != null) {
            profile.preferLanguage(language);
        }
        Currency currency = parseCurrency(event.preferredCurrency());
        if (currency != null) {
            profile.preferCurrency(currency);
        }
        profiles.save(profile);
    }

    /**
     * The sign-in address moved (the verified email-change flow) — the profile's copy follows. Through
     * {@code followAccountEmail}, NOT {@code changeEmail}: that one's social-only guard is load-bearing and
     * must not gain a bypass. Idempotent — a redelivery finds the copy already moved and writes nothing.
     */
    @ApplicationModuleListener
    void on(IamEvent.UserEmailChanged event) {
        profiles.findById(event.userId()).ifPresent(profile -> {
            if (profile.followAccountEmail(event.newEmail())) {
                profiles.save(profile);
            }
        });
    }

    /**
     * The account was deleted — erase this module's copy of the person. The profile row stays (erased),
     * so a redelivery finds it already blank and the erase is idempotent by construction. No profile at
     * all is equally fine: nothing was ever recorded, so there is nothing to erase.
     */
    @ApplicationModuleListener
    void on(IamEvent.UserDeleted event) {
        profiles.findById(event.userId()).ifPresent(profile -> {
            profile.erase();
            profiles.save(profile);
        });
    }

    private static Currency parseCurrency(String code) {
        if (code == null || code.isBlank()) {
            return null;
        }
        try {
            return Currency.fromCode(code);
        } catch (IllegalArgumentException unsupported) {
            return null;
        }
    }
}
