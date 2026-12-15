package com.example.demo.email.listeners.iam;

import com.example.demo.iam.IamEvent;
import com.example.demo.email.application.EmailMessages;
import com.example.demo.email.external.CustomerGateway;
import com.example.demo.email.external.IamGateway;
import com.example.demo.email.domain.EmailSender;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * Sends the forgotten-password reset message in reaction to iam's
 * {@link IamEvent.UserPasswordResetRequested} (published when a reset is requested).
 *
 * <p>Uses {@code @ApplicationModuleListener} — runs asynchronously in its own transaction after the iam
 * transaction commits, keeping the modules decoupled. A delivery failure propagates so the event publication is
 * retried; the reset link is the only way back into a locked-out account.
 */
@Component
class PasswordListener {

    private final EmailSender emails;
    private final EmailMessages messages;
    private final CustomerGateway customers;
    private final IamGateway users;

    PasswordListener(EmailSender emails, EmailMessages messages, CustomerGateway customers, IamGateway users) {
        this.emails = emails;
        this.messages = messages;
        this.customers = customers;
        this.users = users;
    }

    @ApplicationModuleListener
    void on(IamEvent.UserPasswordResetRequested event) {
        emails.send(messages.resetPassword(event.email().value(),
                customers.preferredLanguage(event.userId()).orElse(null),
                users.findRecipient(event.userId()).map(IamGateway.Recipient::displayName).orElse(null),
                event.rawToken(), event.expiresAt()));
    }
}
