package com.example.demo.email.external;

import com.example.demo.customer.CustomerQueries;
import com.example.demo.language.Language;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Anti-corruption gateway to the {@code customer} module — the only place this module asks which language a
 * person reads.
 *
 * <p>The preference lives on the customer profile, not on the iam account, so it is a second gateway beside
 * {@link IamGateway} rather than a field on the recipient. Resolved at SEND time for the same reason the
 * address is: a language kept in a durable event payload would be the language they had when the event was
 * raised.
 *
 * <p>Empty is ordinary and not an error — a visitor who never set one, or an account whose profile has not
 * been created yet. The caller then renders in English, which is what {@code Translated} falls back to anyway.
 */
@Component
public class CustomerGateway {

    private final CustomerQueries customers;

    CustomerGateway(CustomerQueries customers) {
        this.customers = customers;
    }

    /** The language this person reads, or empty when they have expressed no preference. */
    public Optional<Language> preferredLanguage(UUID userId) {
        if (userId == null) {
            return Optional.empty();
        }
        return customers.localePreferences(userId)
                .map(CustomerQueries.LocalePreferences::preferredLanguage);
    }
}
