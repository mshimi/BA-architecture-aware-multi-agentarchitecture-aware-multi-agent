package com.example.demo.email.listeners.iam;

import com.example.demo.email.application.EmailMessages;
import com.example.demo.email.domain.EmailSender;
import com.example.demo.email.external.CustomerGateway;
import com.example.demo.email.external.IamGateway;
import com.example.demo.iam.IamEvent;
import com.example.demo.language.Language;
import java.util.Optional;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * The email-change pair on {@link IamEvent.UserEmailChangeRequested}: the confirmation with the one-time
 * link goes TO THE NEW address (the event carries it — that mailbox must prove itself for the move to
 * land), and a linkless notice goes to the account's CURRENT address, resolved here at send time — the
 * courtesy that makes a hijack attempt visible while the password can still stop it. A vanished current
 * mailbox skips the notice, never the confirmation; {@code @ApplicationModuleListener} — async, own
 * transaction, after commit.
 */
@Component
class EmailChangeListener {

    private final EmailSender emails;
    private final EmailMessages messages;
    private final CustomerGateway customers;
    private final IamGateway users;

    EmailChangeListener(EmailSender emails, EmailMessages messages, CustomerGateway customers, IamGateway users) {
        this.emails = emails;
        this.messages = messages;
        this.customers = customers;
        this.users = users;
    }

    @ApplicationModuleListener
    void on(IamEvent.UserEmailChangeRequested event) {
        Language language = customers.preferredLanguage(event.userId()).orElse(null);
        Optional<IamGateway.Recipient> current = users.findRecipient(event.userId());
        String displayName = current.map(IamGateway.Recipient::displayName).orElse(null);

        emails.send(messages.emailChangeConfirm(event.newEmail().value(), language, displayName,
                event.rawToken(), event.expiresAt()));
        current.ifPresent(recipient -> emails.send(messages.emailChangeNotice(recipient.email(), language,
                displayName, event.newEmail().value())));
    }
}
