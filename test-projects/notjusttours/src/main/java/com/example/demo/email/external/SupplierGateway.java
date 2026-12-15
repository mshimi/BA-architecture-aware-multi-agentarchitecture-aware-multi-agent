package com.example.demo.email.external;

import com.example.demo.supplier.SupplierQueries;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Anti-corruption gateway to the {@code supplier} module — the only place this module asks where a
 * company reads its mail.
 *
 * <p>The reservation inbox, not the owner's: the cancellation notice is operational ("stand down for
 * this booking"), and the reservation address is the one the dispatch desk watches. Resolved at SEND
 * time like every recipient here — an address kept in a durable event payload would be the address they
 * had when the event was raised.
 *
 * <p>Empty is ordinary: a supplier deleted since, or one with no reservation address recorded. The
 * caller skips the send rather than failing the listener.
 */
@Component("emailSupplierGateway") // transfers has its own SupplierGateway; the default name would collide
public class SupplierGateway {

    private final SupplierQueries suppliers;

    SupplierGateway(SupplierQueries suppliers) {
        this.suppliers = suppliers;
    }

    /** Where this company's dispatch desk reads, and what to call them. */
    public Optional<Contact> reservationContact(UUID supplierId) {
        if (supplierId == null) {
            return Optional.empty();
        }
        return suppliers.supplier(supplierId)
                .filter(detail -> detail.reservationEmail() != null && !detail.reservationEmail().isBlank())
                .map(detail -> new Contact(detail.reservationEmail().trim(), detail.companyName()));
    }

    public record Contact(String email, String companyName) {
    }
}
