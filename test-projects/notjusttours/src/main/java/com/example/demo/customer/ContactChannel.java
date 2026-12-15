package com.example.demo.customer;

/**
 * A way of reaching a customer. Public API: it is part of {@link CustomerQueries.CommunicationConsent},
 * so anything about to message a customer can read the ranking — the same reason
 * {@link MessageCategory} lives here.
 *
 * <p>A way of reaching a customer. Members of {@code CommunicationPreferences.channels} in the customer's own
 * order: being in that list means "you may use this", and being first means "use this first".
 *
 * <p>{@link #dispatchable()} is the one distinction that matters between them. Everything here is a legitimate
 * way to reach somebody, but {@link #PHONE} is a person deciding to ring you — no automated send can happen on
 * it. Ranking it first is still meaningful: it tells an agent handling a changed pickup to call rather than
 * message. Automated mail and messages simply skip past it to the next channel in the list.
 */
public enum ContactChannel {

    /** Always available: no account exists without an address, so this can never be removed from the list. */
    EMAIL("Email", true),

    SMS("SMS", true),

    WHATSAPP("WhatsApp", true),

    /** A human calling. Rankable as a preference, never something the system sends on. */
    PHONE("Phone call", false);

    private final String displayName;
    private final boolean dispatchable;

    ContactChannel(String displayName, boolean dispatchable) {
        this.displayName = displayName;
        this.dispatchable = dispatchable;
    }

    public String displayName() {
        return displayName;
    }

    /** Whether the system can send on this channel by itself, as opposed to a person using it. */
    public boolean dispatchable() {
        return dispatchable;
    }
}
