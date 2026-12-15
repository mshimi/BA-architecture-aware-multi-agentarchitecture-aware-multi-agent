package com.example.demo.pushnotification.domain;

/**
 * The kind of customer notification — drives the icon / grouping the frontend renders and lets a customer filter their
 * notification centre. A starting set; extend it as new notification sources are wired in.
 */
public enum NotificationType {

    /** An admin replied on the customer's support conversation. */
    SUPPORT_REPLY,

    /** The customer's support conversation was closed by an admin. */
    SUPPORT_CLOSED,

    /** The pickup details for a booking were added or changed. */
    PICKUP_INFO,

    /** A change to one of the customer's bookings (confirmed, rescheduled, cancelled, …). */
    BOOKING_UPDATE,

    /** A marketing / promotional message. */
    PROMOTION,

    /** Anything that does not fit a more specific kind. */
    GENERAL
}
