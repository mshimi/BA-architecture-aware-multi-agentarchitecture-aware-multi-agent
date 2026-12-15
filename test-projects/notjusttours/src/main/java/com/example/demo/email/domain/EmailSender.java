package com.example.demo.email.domain;

/**
 * Port for actually delivering an {@link EmailMessage}. The transport is an implementation detail: the module
 * logs messages in development and hands them to an SMTP server in production, chosen by configuration, with
 * no caller aware of the difference.
 *
 * <p>Implementations are expected to be synchronous and to throw on failure. Callers are the
 * {@code @ApplicationModuleListener}s, which already run asynchronously after commit and are redelivered by the
 * event publication registry — so a throw here means "retry later", not "lose the message".
 */
public interface EmailSender {

    /**
     * Deliver the message.
     *
     * @throws RuntimeException if delivery failed; the caller's event publication is then retried
     */
    void send(EmailMessage message);
}
