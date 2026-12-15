package com.example.demo.adminnotification.domain;

import java.util.Set;

/**
 * The kinds of platform activity an admin can follow. An admin notification is a <strong>broadcast</strong> — it is
 * raised once per event and delivered to every admin who follows that kind (resolved against their
 * {@link AdminSubscription}; an admin with no saved preferences follows {@link #DEFAULTS all of them}). Extend the set
 * as new admin-relevant sources are wired in.
 */
public enum AdminEventType {

    /** A customer opened a new support conversation. */
    SUPPORT_NEW_TICKET("New support ticket", "A customer opened a new support conversation."),

    /** A customer posted a message on an existing support conversation. */
    SUPPORT_NEW_MESSAGE("New support message", "A customer replied on a support conversation."),

    /** A payment was taken that this system cannot account for — needs a human to refund or fulfil it. */
    PAYMENT_MISMATCH("Unreconciled payment",
            "A payment succeeded at the gateway but the order cannot be fulfilled automatically."),

    /** A customer submitted an on-request booking — ops relays the supplier's answer (admin-mediated v1). */
    BOOKING_REQUEST("Booking request",
            "A customer submitted an on-request booking that needs the supplier's confirmation."),

    /** A flight on an airport ride was restated — the pickup may need re-timing around it. */
    FLIGHT_CHANGED("Flight changed",
            "A transfer's flight details were restated — check whether the pickup time must move."),

    /** A customer asked for refundable credit back in money — the amount is held until an operator decides. */
    PAYOUT_REQUEST("Payout request",
            "A customer requested a credit payout; the money is held until it is approved or rejected.");

    private final String label;
    private final String description;

    AdminEventType(String label, String description) {
        this.label = label;
        this.description = description;
    }

    public String label() {
        return label;
    }

    public String description() {
        return description;
    }

    /** What an admin follows when they have no saved preferences — every event kind. */
    public static final Set<AdminEventType> DEFAULTS = Set.of(values());
}
