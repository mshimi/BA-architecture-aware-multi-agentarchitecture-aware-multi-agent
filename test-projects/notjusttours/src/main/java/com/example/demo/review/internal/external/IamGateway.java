package com.example.demo.review.internal.external;

import com.example.demo.iam.UserDirectory;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Anti-corruption gateway to the {@code iam} module — the only place this module touches an iam type.
 *
 * <p>A review stores its author only as an {@code ownerId}; the name a public testimonial shows (where the
 * customer consented to showing one) is resolved here, at snapshot-rebuild time, never stored on the review
 * — so an account rename or deletion is reflected on the next rebuild rather than frozen forever.
 */
@Component("reviewIamGateway")
public class IamGateway {

    private final UserDirectory users;

    IamGateway(UserDirectory users) {
        this.users = users;
    }

    /** The user's display name, or empty when the account is gone or carries none (caller renders Anonymous). */
    public Optional<Author> findAuthor(UUID userId) {
        return users.findContact(userId)
                .filter(contact -> contact.displayName() != null && !contact.displayName().isBlank())
                .map(contact -> new Author(contact.displayName()));
    }

    /**
     * The name a public quote signs with — "Marie L." — or {@code null} when the account is gone or
     * nameless (the caller renders its Anonymous placeholder). The shortening lives HERE so every public
     * surface that shows an author (homepage testimonials, excursion review cards) abbreviates identically:
     * a full surname never reaches a public payload.
     */
    public String publicAuthorName(UUID userId) {
        return findAuthor(userId).map(author -> shortened(author.displayName())).orElse(null);
    }

    private static String shortened(String displayName) {
        String[] parts = displayName.trim().split("\\s+");
        if (parts.length == 1) {
            return parts[0];
        }
        return parts[0] + " " + parts[parts.length - 1].charAt(0) + ".";
    }

    /** A resolved author, in this module's own terms. */
    public record Author(String displayName) {
    }
}
