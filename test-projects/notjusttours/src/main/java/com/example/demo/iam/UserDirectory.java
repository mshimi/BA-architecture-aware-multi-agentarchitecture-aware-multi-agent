package com.example.demo.iam;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Read-side lookup of a user's contact details by id — the module's answer to "who do I address this message
 * to?".
 *
 * <p>Exists so that other modules do not have to carry addresses around in their events: {@code iam} owns the
 * user's email, so an event only needs to name the user (an id) and the consumer resolves the address here,
 * fresh, at send time. That keeps personal data out of the durable {@code event_publication} rows and means a
 * changed address is picked up automatically.
 */
public interface UserDirectory {

    /**
     * The user's contact details, or empty when no such user exists (a deleted account, or an id from an event
     * whose user has since been purged). Callers are expected to skip silently rather than fail.
     */
    Optional<UserContact> findContact(UUID userId);

    /**
     * Every account that currently holds {@code role} and is not deleted — meant for the small staff roles
     * (the {@code admin} module lists its administrators through it), never for the customer population.
     */
    List<UserContact> findContactsByRole(Role role);

    /**
     * How to address a user: the email plus a display name for the greeting. {@code displayName} may be blank
     * if the account never captured one.
     */
    record UserContact(UUID userId, String email, String displayName) {
    }
}
