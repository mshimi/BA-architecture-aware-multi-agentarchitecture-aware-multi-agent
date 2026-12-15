package com.example.demo.customer;

import java.time.Instant;
import java.util.UUID;

/**
 * Domain events emitted by the {@code customer} aggregates. One event per aggregate — fired on every
 * mutation — so consumers (a CRM sync, a marketing-list updater, audit, a recommendations index) track a
 * single signal per kind.
 *
 * <p>Sealed so consumers can exhaustively {@code switch}. Published automatically when the aggregate is
 * saved (each aggregate extends {@code AbstractAggregateRoot} and {@code registerEvent}s these).
 *
 * <p>The {@code userId} is the {@code iam} {@code User} id — the customer module references the account by
 * id only (no code coupling to the {@code iam} internals).
 */
public sealed interface CustomerEvent {

    /** When the change occurred. */
    Instant occurredAt();

    /** A customer's profile was created or changed (contact, preferences, personal details, locale…). */
    record ProfileStateChanged(UUID userId, Instant occurredAt) implements CustomerEvent {
        public ProfileStateChanged(UUID userId) {
            this(userId, Instant.now());
        }
    }

    /**
     * The customer changed the name they travel under. Raised <strong>only when a name actually differs</strong>
     * — resubmitting an unchanged form is not a rename, and a consumer reissuing vouchers must not be woken by
     * one.
     *
     * <p>Rides alongside {@link ProfileStateChanged} rather than replacing it: that one says "something about
     * this profile moved", this one says what, for the consumers that only care about this. Anything already
     * carrying the old name — an issued voucher, a manifest sent to a supplier, a CRM record — reacts here.
     *
     * <p>Both the previous and current values are carried so a consumer can act without re-reading the
     * profile, and so an audit can answer "what was it before?" from the event alone.
     */
    record NameChanged(UUID userId, String previousFirstName, String previousLastName,
                       String firstName, String lastName, Instant occurredAt) implements CustomerEvent {

        public NameChanged(UUID userId, String previousFirstName, String previousLastName,
                           String firstName, String lastName) {
            this(userId, previousFirstName, previousLastName, firstName, lastName, Instant.now());
        }

        /** "Ada Lovelace" — the name as it now reads. */
        public String displayName() {
            return lastName == null ? firstName : firstName + " " + lastName;
        }
    }

    /**
     * The customer changed the address they are contacted on. Raised only when it actually differs.
     *
     * <p>Only reachable for an account that signs in with a social provider — an email + password account's
     * address is its sign-in identifier and the aggregate refuses to change it. So this event never means "the
     * customer's login moved"; it means "write to them somewhere else from now on".
     *
     * <p>The previous address is carried because that is the one a consumer must stop using, and the one a
     * confirmation ("we have changed your email from …") has to name.
     */
    record EmailChanged(UUID userId, String previousEmail, String email, Instant occurredAt)
            implements CustomerEvent {

        public EmailChanged(UUID userId, String previousEmail, String email) {
            this(userId, previousEmail, email, Instant.now());
        }
    }
}
