package com.example.demo.adminnotification.application;

import com.example.demo.adminnotification.domain.AdminEventType;
import com.example.demo.adminnotification.domain.AdminNotification;
import com.example.demo.adminnotification.domain.AdminPayload;
import com.example.demo.adminnotification.domain.AdminNotificationRepository;
import com.example.demo.shared.annotations.UseCase;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Raises a broadcast {@link AdminNotification} — one per event, delivered to every admin who follows its
 * {@link AdminEventType}. Called by the module's event listeners (e.g. on customer support activity); each typed
 * method pairs the type with its matching {@link AdminPayload} so the two can never drift. Saving publishes
 * {@code AdminNotificationCreated}, which the push listener fans out to connected followers.
 */
@UseCase
public class RegisterAdminNotificationUseCase {

    private final AdminNotificationRepository notifications;

    RegisterAdminNotificationUseCase(AdminNotificationRepository notifications) {
        this.notifications = notifications;
    }

    /** A customer opened a new support conversation. */
    @Transactional
    public void supportNewTicket(UUID ticketId, String subject, String category) {
        notifications.save(AdminNotification.create(AdminEventType.SUPPORT_NEW_TICKET,
                new AdminPayload.SupportTicket(ticketId, subject, category), null));
    }

    /**
     * A new message was posted on a conversation — by the customer ({@code fromAdmin=false}, {@code actorAdminId=null})
     * or by an admin replying ({@code fromAdmin=true}, {@code actorAdminId} = the replier, who is then excluded so only
     * the other admins are notified).
     */
    @Transactional
    public void supportNewMessage(UUID ticketId, String excerpt, boolean fromAdmin, UUID actorAdminId) {
        notifications.save(AdminNotification.create(AdminEventType.SUPPORT_NEW_MESSAGE,
                new AdminPayload.SupportMessage(ticketId, excerpt, fromAdmin), actorAdminId));
    }

    /**
     * A payment succeeded at the gateway but cannot be reconciled locally — money taken, nothing fulfilled. Raised
     * for every admin (no actor to exclude): whoever sees it first refunds the charge or fulfils the order by hand.
     */
    @Transactional
    public void paymentMismatch(UUID orderId, String sessionId, String reason) {
        notifications.save(AdminNotification.create(AdminEventType.PAYMENT_MISMATCH,
                new AdminPayload.PaymentMismatch(orderId, sessionId, reason), null));
    }

    /**
     * A customer submitted an on-request booking — ops relays the supplier's answer before {@code answerUntil}
     * (admin-mediated v1; docs/features/on-request-booking.md §6.6).
     */
    @Transactional
    public void bookingRequest(UUID orderId, String reference, String answerUntil) {
        bookingRequest(orderId, reference, answerUntil, false);
    }

    /** As above; {@code reminder} true marks the once-per-request approaching-deadline nudge (§6.5). */
    @Transactional
    public void bookingRequest(UUID orderId, String reference, String answerUntil, boolean reminder) {
        notifications.save(AdminNotification.create(AdminEventType.BOOKING_REQUEST,
                new AdminPayload.BookingRequest(orderId, reference, answerUntil, reminder), null));
    }

    /**
     * A transfer's flight was restated — the pickup may need re-timing, and whoever typed the flight change
     * must not be the only person who could remember that.
     */
    @Transactional
    public void flightChanged(String reference, UUID rideId) {
        notifications.save(AdminNotification.create(AdminEventType.FLIGHT_CHANGED,
                new AdminPayload.FlightChanged(reference, rideId), null));
    }

    /** A customer asked for a credit payout — the held money waits on an operator's decision. */
    @Transactional
    public void payoutRequested(UUID requestId, UUID customerId, String amount) {
        notifications.save(AdminNotification.create(AdminEventType.PAYOUT_REQUEST,
                new AdminPayload.PayoutRequested(requestId, customerId, amount), null));
    }
}
