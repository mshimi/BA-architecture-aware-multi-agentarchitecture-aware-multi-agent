package com.example.demo.pushnotification.domain;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Builds a {@link CustomerNotification} for each {@link NotificationType}, pairing the type with its matching
 * {@link Payload} so the two can never drift. Callers use these instead of {@link CustomerNotification#create} +
 * a hand-built payload (which could be mismatched). {@code customerEmail} may be {@code null} when the recipient's
 * address is not known.
 */
public final class CustomerNotificationFactory {

    private CustomerNotificationFactory() {
    }

    /** {@link NotificationType#SUPPORT_REPLY}: an admin replied on the customer's support conversation. */
    public static CustomerNotification supportReply(UUID recipientId, String customerEmail, UUID ticketId,
            String excerpt) {
        return CustomerNotification.create(recipientId, customerEmail, NotificationType.SUPPORT_REPLY,
                new SupportReplyPayload(ticketId, excerpt));
    }

    /** {@link NotificationType#SUPPORT_CLOSED}: an admin closed the customer's support conversation. */
    public static CustomerNotification supportClosed(UUID recipientId, String customerEmail, UUID ticketId) {
        return CustomerNotification.create(recipientId, customerEmail, NotificationType.SUPPORT_CLOSED,
                new SupportClosedPayload(ticketId));
    }

    /** {@link NotificationType#PICKUP_INFO}: the pickup details for a booking were added or changed. */
    public static CustomerNotification pickupInfo(UUID recipientId, String customerEmail, String bookingReference,
            LocalDateTime pickupAt, String pickupPoint) {
        return CustomerNotification.create(recipientId, customerEmail, NotificationType.PICKUP_INFO,
                new PickupInfoPayload(bookingReference, pickupAt, pickupPoint));
    }

    /** {@link NotificationType#BOOKING_UPDATE}: a change to one of the customer's bookings. */
    public static CustomerNotification bookingUpdate(UUID recipientId, String customerEmail, String bookingReference,
            String change) {
        return CustomerNotification.create(recipientId, customerEmail, NotificationType.BOOKING_UPDATE,
                new BookingUpdatePayload(bookingReference, change));
    }

    /** {@link NotificationType#PROMOTION}: a marketing message with an optional promo code. */
    public static CustomerNotification promotion(UUID recipientId, String customerEmail, String headline,
            String promoCode) {
        return CustomerNotification.create(recipientId, customerEmail, NotificationType.PROMOTION,
                new PromotionPayload(headline, promoCode));
    }

    /** {@link NotificationType#GENERAL}: a free-text notification without a more specific kind. */
    public static CustomerNotification general(UUID recipientId, String customerEmail, String title, String message) {
        return CustomerNotification.create(recipientId, customerEmail, NotificationType.GENERAL,
                new GeneralPayload(title, message));
    }
}
