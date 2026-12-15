package com.example.demo.email.listeners.support;

import com.example.demo.email.application.EmailMessages;
import com.example.demo.email.external.CustomerGateway;
import com.example.demo.email.external.IamGateway;
import com.example.demo.email.domain.EmailSender;
import com.example.demo.support.SupportEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * Sends the support notifications in reaction to the {@code support} module's domain events: email the customer
 * when an admin replies, alert staff when a customer opens a ticket. The notify policy lives here — a reply with no
 * known customer address is skipped, and an admin-opened ticket raises no staff alert.
 * {@code @ApplicationModuleListener} — async, own transaction, after commit.
 *
 * <p>The staff alert needs somewhere to go: set {@code notification.email.support-inbox}. Left unset, the alert
 * is skipped with a warning rather than failing the listener — a missing ops address must not make the event
 * publication retry forever.
 */
@Component
class SupportListener {

    private static final Logger log = LoggerFactory.getLogger(SupportListener.class);

    private final EmailSender emails;
    private final EmailMessages messages;
    private final CustomerGateway customers;
    private final IamGateway users;
    private final String supportInbox;

    SupportListener(EmailSender emails, EmailMessages messages, CustomerGateway customers, IamGateway users,
            @Value("${notification.email.support-inbox:}") String supportInbox) {
        this.emails = emails;
        this.messages = messages;
        this.customers = customers;
        this.users = users;
        this.supportInbox = supportInbox == null ? "" : supportInbox.trim();
    }

    @ApplicationModuleListener
    void on(SupportEvent.AdminReplied event) {
        if (event.customerEmail() == null || event.customerEmail().isBlank()) {
            return; // no known address to reach the customer on
        }
        emails.send(messages.supportReplied(event.customerEmail(),
                customers.preferredLanguage(event.userId()).orElse(null),
                users.findRecipient(event.userId()).map(IamGateway.Recipient::displayName).orElse(null),
                event.excerpt()));
    }

    @ApplicationModuleListener
    void on(SupportEvent.TicketOpened event) {
        if (event.openedByAdmin()) {
            return; // the admin opened it — no staff alert needed
        }
        if (supportInbox.isBlank()) {
            log.warn("support: no notification.email.support-inbox configured — new ticket {} raised no staff alert",
                    event.ticketId());
            return;
        }
        emails.send(messages.newTicketAlert(supportInbox, event.subject(), event.category()));
    }
}
