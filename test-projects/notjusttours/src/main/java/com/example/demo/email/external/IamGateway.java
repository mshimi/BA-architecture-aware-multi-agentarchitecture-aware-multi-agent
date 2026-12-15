package com.example.demo.email.external;

import com.example.demo.iam.UserDirectory;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Anti-corruption gateway to the {@code iam} module — the only place this module touches an iam type.
 *
 * <p>Events that name a user by id (a booking's owner, for instance) are resolved to an address here, at send
 * time, rather than carrying personal data in the durable event payload.
 */
@Component("notificationIamGateway")
public class IamGateway {

    private final UserDirectory users;

    IamGateway(UserDirectory users) {
        this.users = users;
    }

    /** The user's address and display name, or empty when the account is gone (caller then skips the send). */
    public Optional<Recipient> findRecipient(UUID userId) {
        return users.findContact(userId)
                .filter(contact -> contact.email() != null && !contact.email().isBlank())
                .map(contact -> new Recipient(contact.email(), contact.displayName()));
    }

    /** A resolved addressee, in this module's own terms. */
    public record Recipient(String email, String displayName) {
    }
}
