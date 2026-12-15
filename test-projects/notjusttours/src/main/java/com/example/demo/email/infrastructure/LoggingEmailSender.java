package com.example.demo.email.infrastructure;

import com.example.demo.email.domain.EmailMessage;
import com.example.demo.email.domain.EmailSender;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The development {@link EmailSender}: writes the whole message to the log instead of sending it.
 *
 * <p>This is what lets the account flows work end-to-end on a laptop with no mail server and no provider
 * account — the verification and password-reset links appear in the console, ready to click. It is the
 * fallback: configure {@code spring.mail.host} and {@link SmtpEmailSender} takes over.
 *
 * <p><strong>Never enable this in production.</strong> It logs one-time links in clear text, which is exactly
 * the at-rest exposure real delivery avoids. {@link EmailInfraConfig} picks it only when no mail host is set.
 */
class LoggingEmailSender implements EmailSender {

    private static final Logger log = LoggerFactory.getLogger(LoggingEmailSender.class);

    @Override
    public void send(EmailMessage message) {
        log.info("""

                ──────── email (not sent — logging sender) ────────
                To:      {}
                Subject: {}
                Files:   {}

                {}
                ──────────────────────────────────────────────────""",
                message.to(), message.subject(), files(message), message.body());
    }

    /**
     * Attachment names and sizes, never their bytes. A voucher that failed to render shows up here as
     * {@code none} — which is the one thing worth being able to see on a laptop, since the mail still sends.
     */
    private static String files(EmailMessage message) {
        if (!message.hasAttachments()) {
            return "none";
        }
        return message.attachments().stream()
                .map(a -> a.filename() + " (" + a.contentType() + ", " + a.sizeBytes() + " bytes)")
                .collect(java.util.stream.Collectors.joining(", "));
    }
}
