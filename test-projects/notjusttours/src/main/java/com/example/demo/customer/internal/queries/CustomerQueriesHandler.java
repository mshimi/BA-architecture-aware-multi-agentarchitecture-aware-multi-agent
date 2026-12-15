package com.example.demo.customer.internal.queries;

import com.example.demo.customer.CustomerQueries;
import com.example.demo.customer.internal.domain.profile.CommunicationPreferences;
import com.example.demo.customer.internal.domain.profile.CustomerProfileRepository;
import com.example.demo.shared.annotations.Queries;
import java.util.Optional;
import java.util.UUID;

/**
 * Read-side handler implementing {@link CustomerQueries}: reads the {@code CustomerProfile} by user id for locale
 * preferences. (Liked-excursion reads moved to the {@code favorites} module.)
 */
@Queries
class CustomerQueriesHandler implements CustomerQueries {

    private final CustomerProfileRepository profiles;

    CustomerQueriesHandler(CustomerProfileRepository profiles) {
        this.profiles = profiles;
    }

    @Override
    public Optional<LocalePreferences> localePreferences(UUID userId) {
        return profiles.findById(userId)
                .map(profile -> new LocalePreferences(profile.preferredLanguage(), profile.preferredCurrency()));
    }

    @Override
    public Optional<PrefillProfile> prefillProfile(UUID userId) {
        return profiles.findById(userId)
                .map(profile -> new PrefillProfile(profile.phone(), profile.nationality(), profile.birthdate()));
    }

    @Override
    public Optional<CommunicationConsent> communicationConsent(UUID userId) {
        return profiles.findById(userId).map(profile -> {
            CommunicationPreferences preferences = profile.communications();
            return new CommunicationConsent(
                    preferences.allowedCategories(),
                    preferences.dispatchableChannels(),
                    profile.contact().whatsapp());
        });
    }
}
