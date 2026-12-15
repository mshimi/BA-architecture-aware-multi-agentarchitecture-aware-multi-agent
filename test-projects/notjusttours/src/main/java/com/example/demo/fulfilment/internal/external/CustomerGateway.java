package com.example.demo.fulfilment.internal.external;

import com.example.demo.customer.CustomerQueries;
import com.example.demo.language.Language;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Anti-corruption gateway over the {@code customer} module — the single place fulfilment reads a customer's saved
 * language, to decide which language to render their travel voucher in.
 *
 * <p>Empty means "no stated preference", not "English": the caller owns the fallback, because the ladder differs
 * per surface. A download honours an explicit {@code ?lang} first; the confirmation email has no such request to
 * read and goes straight to the saved preference.
 *
 * <p>The bean name is prefixed because {@code email} has a class of the same simple name.
 */
@Component("fulfilmentCustomerGateway")
public class CustomerGateway {

    private final CustomerQueries customers;

    public CustomerGateway(CustomerQueries customers) {
        this.customers = customers;
    }

    /** The customer's chosen language, or empty when they have no profile or have never chosen one. */
    public Optional<Language> preferredLanguage(UUID userId) {
        if (userId == null) {
            return Optional.empty();
        }
        return customers.localePreferences(userId)
                .map(CustomerQueries.LocalePreferences::preferredLanguage);
    }
}
