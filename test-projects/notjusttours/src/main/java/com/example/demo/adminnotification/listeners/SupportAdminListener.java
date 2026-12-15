package com.example.demo.adminnotification.listeners;

import com.example.demo.adminnotification.application.RegisterAdminNotificationUseCase;
import com.example.demo.support.SupportEvent;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * Raises admin notifications from support activity so the admins who follow it see every new message on a
 * conversation — a customer's message <em>and</em> a colleague's reply (the replier themselves is excluded). Reacts
 * to support's public events: a customer opening a conversation ({@link SupportEvent.TicketOpened}, not an
 * admin-started one), a customer posting a message ({@link SupportEvent.CustomerMessagePosted}), and an admin
 * replying ({@link SupportEvent.AdminReplied}). {@code @ApplicationModuleListener} — async, own transaction, after
 * commit.
 */
@Component
class SupportAdminListener {

    private final RegisterAdminNotificationUseCase register;

    SupportAdminListener(RegisterAdminNotificationUseCase register) {
        this.register = register;
    }

    @ApplicationModuleListener
    void on(SupportEvent.TicketOpened event) {
        if (event.openedByAdmin()) {
            return; // an admin started this chat — not a customer action to alert on
        }
        register.supportNewTicket(event.ticketId(), event.subject(), event.category());
    }

    @ApplicationModuleListener
    void on(SupportEvent.CustomerMessagePosted event) {
        register.supportNewMessage(event.ticketId(), event.excerpt(), false, null);
    }

    @ApplicationModuleListener
    void on(SupportEvent.AdminReplied event) {
        // A colleague replied to the customer — notify the other admins (the replier is excluded via actorAdminId).
        register.supportNewMessage(event.ticketId(), event.excerpt(), true, event.adminId());
    }
}
