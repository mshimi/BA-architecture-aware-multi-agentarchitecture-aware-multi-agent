package com.example.demo.cart.internal.external;

import com.example.demo.customer.CustomerQueries;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Anti-corruption gateway over the {@code customer} module — the single place the booking module reads a customer's
 * saved data to pre-fill booking fields at add-to-cart time. Wraps {@link CustomerQueries} and maps to the
 * booking-owned {@link ProfileInfo}.
 */
@Component("cartCustomerGateway")
public class CustomerGateway {

    private final CustomerQueries customers;

    CustomerGateway(CustomerQueries customers) {
        this.customers = customers;
    }

    /** The customer's saved profile data for booking-field pre-fill, or empty when they have no profile. */
    public Optional<ProfileInfo> prefillProfile(UUID userId) {
        return customers.prefillProfile(userId)
                .map(profile -> new ProfileInfo(profile.phone(), profile.nationality(), profile.birthdate()));
    }

    /** The booking module's own view of a customer's pre-fill data; any field may be {@code null}. */
    public record ProfileInfo(String phone, String nationality, LocalDate birthdate) {
    }
}
