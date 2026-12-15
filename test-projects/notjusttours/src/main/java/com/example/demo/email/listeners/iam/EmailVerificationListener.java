package com.example.demo.email.listeners.iam;

import com.example.demo.iam.IamEvent;
import com.example.demo.email.application.EmailMessages;
import com.example.demo.email.external.CustomerGateway;
import com.example.demo.email.external.IamGateway;
import com.example.demo.email.domain.EmailSender;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * Sends the account email-verification message in reaction to iam's
 * {@link IamEvent.UserAccountVerificationRequested} (published when a pending account is registered or a resend is
 * requested).
 *
 * <p>Uses {@code @ApplicationModuleListener} — runs asynchronously in its own transaction after the iam
 * transaction commits, keeping the modules decoupled. A delivery failure propagates so the event publication is
 * retried: without this message an email-registered account can never sign in, so losing it is not an option.
 */
@Component
class EmailVerificationListener {

    private final EmailSender emails;
    private final EmailMessages messages;
    private final CustomerGateway customers;
    private final IamGateway users;

    EmailVerificationListener(EmailSender emails, EmailMessages messages, CustomerGateway customers, IamGateway users) {
        this.emails = emails;
        this.messages = messages;
        this.customers = customers;
        this.users = users;
    }

    @ApplicationModuleListener
    void on(IamEvent.UserAccountVerificationRequested event) {
        emails.send(messages.verifyEmail(event.email().value(),
                customers.preferredLanguage(event.userId()).orElse(null),
                users.findRecipient(event.userId()).map(IamGateway.Recipient::displayName).orElse(null),
                event.rawToken(), event.expiresAt()));
    }
}
