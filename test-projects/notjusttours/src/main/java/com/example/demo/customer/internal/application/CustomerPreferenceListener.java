package com.example.demo.customer.internal.application;

import com.example.demo.customer.LocalePreferenceChanged;
import com.example.demo.customer.internal.domain.profile.CustomerProfile;
import com.example.demo.customer.internal.domain.profile.CustomerProfileRepository;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * Syncs an authenticated visitor's storefront locale choice onto their {@link CustomerProfile}. Reacts to
 * {@link LocalePreferenceChanged} (published by the storefront) — updates whichever of language / currency
 * is present on the event. The profile already exists for a signed-in user (provisioned at registration);
 * it's a defensive no-op if somehow absent.
 */
@Component
class CustomerPreferenceListener {

    private final CustomerProfileRepository profiles;

    CustomerPreferenceListener(CustomerProfileRepository profiles) {
        this.profiles = profiles;
    }

    @ApplicationModuleListener
    void on(LocalePreferenceChanged event) {
        profiles.findById(event.userId()).ifPresent(profile -> {
            if (event.language() != null) {
                profile.preferLanguage(event.language());
            }
            if (event.currency() != null) {
                profile.preferCurrency(event.currency());
            }
            profiles.save(profile);
        });
    }
}
