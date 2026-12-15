package com.example.demo.email.listeners.iam;

import com.example.demo.email.application.EmailMessages;
import com.example.demo.email.domain.EmailSender;
import com.example.demo.email.external.CustomerGateway;
import com.example.demo.email.external.IamGateway;
import com.example.demo.iam.IamEvent;
import com.example.demo.iam.SignupSource;
import java.util.Locale;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * The sign-in-method notices on {@link IamEvent.CredentialLinked} / {@link IamEvent.CredentialUnlinked} —
 * did-you-do-this mails to the account's own address, linkless like every notice in this package. A
 * vanished mailbox skips the send rather than failing the listener; {@code @ApplicationModuleListener} —
 * async, own transaction, after commit.
 */
@Component
class CredentialListener {

    private final EmailSender emails;
    private final EmailMessages messages;
    private final CustomerGateway customers;
    private final IamGateway users;

    CredentialListener(EmailSender emails, EmailMessages messages, CustomerGateway customers, IamGateway users) {
        this.emails = emails;
        this.messages = messages;
        this.customers = customers;
        this.users = users;
    }

    @ApplicationModuleListener
    void on(IamEvent.CredentialLinked event) {
        users.findRecipient(event.userId()).ifPresent(recipient -> emails.send(messages.credentialLinked(
                recipient.email(), customers.preferredLanguage(event.userId()).orElse(null),
                recipient.displayName(), brandName(event.source()))));
    }

    @ApplicationModuleListener
    void on(IamEvent.CredentialUnlinked event) {
        users.findRecipient(event.userId()).ifPresent(recipient -> emails.send(messages.credentialUnlinked(
                recipient.email(), customers.preferredLanguage(event.userId()).orElse(null),
                recipient.displayName(), brandName(event.source()))));
    }

    /** GOOGLE → "Google" — a brand name in every language, so it is cased here, not translated. */
    private static String brandName(SignupSource source) {
        String name = source.name().toLowerCase(Locale.ROOT);
        return Character.toUpperCase(name.charAt(0)) + name.substring(1);
    }
}
