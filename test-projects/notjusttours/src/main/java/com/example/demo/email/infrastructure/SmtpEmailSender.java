package com.example.demo.email.infrastructure;

import com.example.demo.email.domain.EmailAttachment;
import com.example.demo.email.domain.EmailMessage;
import com.example.demo.email.domain.EmailSender;
import jakarta.mail.internet.MimeMessage;
import java.nio.charset.StandardCharsets;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;

/**
 * The production {@link EmailSender}: hands the message to an SMTP server via Spring's {@link JavaMailSender}.
 *
 * <p>Sent as <strong>multipart/alternative</strong> when the message carries HTML — both parts, text first, so
 * the client picks. Never HTML alone: a text-only client, a screen reader and a spam filter all want the plain
 * part, and it costs nothing because the templates are authored as text anyway.
 *
 * <p>Selected by {@link EmailInfraConfig} only when {@code spring.mail.host} is configured — otherwise the
 * module falls back to {@link LoggingEmailSender}, so a developer never needs mail credentials. Every setting
 * comes from configuration/environment; nothing is hard-coded and no provider is assumed.
 *
 * <p>Delivery failures propagate on purpose: the callers are {@code @ApplicationModuleListener}s, whose event
 * publications are retried, so a bounced connection means "try again later" rather than a silently dropped
 * verification link.
 */
class SmtpEmailSender implements EmailSender {

    private static final Logger log = LoggerFactory.getLogger(SmtpEmailSender.class);

    private final JavaMailSender mailSender;
    private final String from;

    SmtpEmailSender(JavaMailSender mailSender, String from) {
        this.mailSender = mailSender;
        this.from = from;
    }

    @Override
    public void send(EmailMessage message) {
        MimeMessage mime = mailSender.createMimeMessage();
        try {
            // An attachment forces multipart/MIXED even for a text-only body, so the helper must be told to be
            // multipart whenever either is present — otherwise addAttachment throws.
            boolean multipart = message.hasHtml() || message.hasAttachments();
            MimeMessageHelper helper =
                    new MimeMessageHelper(mime, multipart, StandardCharsets.UTF_8.name());
            if (!from.isBlank()) {
                helper.setFrom(from);
            }
            helper.setTo(message.to());
            helper.setSubject(message.subject());
            if (message.hasHtml()) {
                helper.setText(message.body(), message.html());
            } else {
                helper.setText(message.body());
            }
            for (EmailAttachment attachment : message.attachments()) {
                helper.addAttachment(attachment.filename(),
                        new ByteArrayResource(attachment.content()), attachment.contentType());
            }
        } catch (jakarta.mail.MessagingException e) {
            // Composition failed, not delivery — retrying an unbuildable message would loop forever.
            throw new IllegalStateException("email: could not compose the message for " + message.to(), e);
        }

        mailSender.send(mime);
        log.debug("email sent to {} — {} ({}{})", message.to(), message.subject(),
                message.hasHtml() ? "multipart" : "text only",
                message.hasAttachments() ? ", " + message.attachments().size() + " attachment(s)" : "");
    }
}
