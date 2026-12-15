package com.example.demo.support.internal.domain;

/**
 * The kind of a message, which decides visibility: {@link #CUSTOMER_MESSAGE} and {@link #ADMIN_REPLY} show in the
 * customer chat; {@link #ADMIN_NOTE} is admin-only (never shown to the customer, never notifies).
 */
public enum MessageKind {
    CUSTOMER_MESSAGE,
    ADMIN_REPLY,
    ADMIN_NOTE;

    /** Whether a message of this kind is authored by an admin (drives bubble alignment / read models). */
    public boolean fromAdmin() {
        return this == ADMIN_REPLY || this == ADMIN_NOTE;
    }

    /** Whether this is an admin-only private note. */
    public boolean isNote() {
        return this == ADMIN_NOTE;
    }
}
