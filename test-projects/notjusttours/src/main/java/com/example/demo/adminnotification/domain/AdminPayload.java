package com.example.demo.adminnotification.domain;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import java.util.UUID;

/**
 * The type-specific detail carried by an {@link AdminNotification}, persisted as a JSON document on the aggregate
 * (polymorphic — one concrete {@code record} per {@link AdminEventType}, tagged with a {@code kind} discriminator so
 * the right record is restored on read). Mirrors the customer side's {@code Payload}. Cross-module references (a
 * ticket id, a booking reference) are plain ids / strings, so this module stays decoupled from {@code support} /
 * {@code booking}.
 */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "kind")
@JsonSubTypes({
    @JsonSubTypes.Type(value = AdminPayload.SupportTicket.class, name = "SUPPORT_NEW_TICKET"),
    @JsonSubTypes.Type(value = AdminPayload.SupportMessage.class, name = "SUPPORT_NEW_MESSAGE"),
    @JsonSubTypes.Type(value = AdminPayload.PaymentMismatch.class, name = "PAYMENT_MISMATCH"),
    @JsonSubTypes.Type(value = AdminPayload.BookingRequest.class, name = "BOOKING_REQUEST"),
    @JsonSubTypes.Type(value = AdminPayload.FlightChanged.class, name = "FLIGHT_CHANGED"),
    @JsonSubTypes.Type(value = AdminPayload.PayoutRequested.class, name = "PAYOUT_REQUEST")
})
public sealed interface AdminPayload
        permits AdminPayload.SupportTicket, AdminPayload.SupportMessage, AdminPayload.PaymentMismatch,
        AdminPayload.BookingRequest, AdminPayload.FlightChanged, AdminPayload.PayoutRequested {

    /** {@link AdminEventType#SUPPORT_NEW_TICKET}: a customer opened a conversation. */
    record SupportTicket(UUID ticketId, String subject, String category) implements AdminPayload {
    }

    /**
     * {@link AdminEventType#SUPPORT_NEW_MESSAGE}: a new message on a conversation — from the customer, or from an
     * admin replying (so other admins see the reply happened). {@code fromAdmin} tells the two apart; {@code excerpt}
     * is a short preview.
     */
    record SupportMessage(UUID ticketId, String excerpt, boolean fromAdmin) implements AdminPayload {
    }

    /**
     * {@link AdminEventType#PAYMENT_MISMATCH}: the gateway took the customer's money but the order cannot be
     * fulfilled automatically. {@code sessionId} is the gateway's session reference (the handle ops needs to find
     * the charge and refund it); {@code orderId} is best-effort and may be {@code null} when the payment has no
     * local record at all; {@code reason} is a short stable token, not a message.
     */
    record PaymentMismatch(UUID orderId, String sessionId, String reason) implements AdminPayload {
    }

    /**
     * {@link AdminEventType#BOOKING_REQUEST}: an on-request order awaits the supplier's answer — ops enters
     * it on {@code /api/admin/booking-requests} (admin-mediated v1). {@code reference} is the order reference
     * the whole conversation runs under; {@code answerUntil} is the deadline as ISO text. {@code reminder}
     * is true on the once-per-request approaching-deadline nudge (§6.5) — a wrapper, not a primitive, so
     * rows written before the field existed deserialize as null rather than fail.
     */
    record BookingRequest(UUID orderId, String reference, String answerUntil, Boolean reminder)
            implements AdminPayload {
    }

    /**
     * {@link AdminEventType#FLIGHT_CHANGED}: the flight on ride {@code rideId} of booking {@code reference}
     * was restated — the change itself never moves the pickup, so ops decides whether the collection time
     * must follow ({@code SetPickupTime} is its own act).
     */
    record FlightChanged(String reference, UUID rideId) implements AdminPayload {
    }

    /**
     * {@link AdminEventType#PAYOUT_REQUEST}: a customer asked for credit back in money. {@code amount} is
     * display text ("50.00 EUR") — the desk at {@code /api/admin/payout-requests} carries the real figures.
     */
    record PayoutRequested(UUID requestId, UUID customerId, String amount) implements AdminPayload {
    }
}
