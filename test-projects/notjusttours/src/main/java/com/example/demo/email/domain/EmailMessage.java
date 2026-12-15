package com.example.demo.email.domain;

import java.util.List;

/**
 * One outbound email, fully composed: who it goes to, what it says, and — optionally — how it looks and what
 * travels with it.
 *
 * <p><strong>The plain text is never optional.</strong> {@code body} is the message; {@code html} is a richer
 * alternative for clients that want one. Sent as multipart/alternative, so a screen reader, a watch, a text-only
 * client and a spam filter all still get the words. HTML-only mail is both an accessibility and a deliverability
 * mistake, and the plain part costs nothing here because the templates are authored as text in the first place.
 *
 * @param to          the recipient address
 * @param subject     the subject line
 * @param body        the message body (plain text; {@code \n} line breaks)
 * @param html        the same message as HTML, or null to send text only
 * @param attachments files travelling with the message — empty for almost every mail this module sends
 */
public record EmailMessage(String to, String subject, String body, String html,
        List<EmailAttachment> attachments) {

    public EmailMessage {
        if (to == null || to.isBlank()) {
            throw new IllegalArgumentException("email: a recipient address is required");
        }
        if (subject == null || subject.isBlank()) {
            throw new IllegalArgumentException("email: a subject is required");
        }
        attachments = attachments == null ? List.of() : List.copyOf(attachments);
    }

    /** A message with no attachments — the shape almost every caller composes. */
    public EmailMessage(String to, String subject, String body, String html) {
        this(to, subject, body, html, List.of());
    }

    /** A text-only message — what the logging sender and the older callers compose. */
    public EmailMessage(String to, String subject, String body) {
        this(to, subject, body, null, List.of());
    }

    /** Whether an HTML alternative should be sent alongside the text. */
    public boolean hasHtml() {
        return html != null && !html.isBlank();
    }

    /** Whether anything travels with the message. */
    public boolean hasAttachments() {
        return !attachments.isEmpty();
    }

    /**
     * The same message carrying {@code attachment}, or unchanged when it is null.
     *
     * <p>Null is the ordinary case rather than a mistake: a caller attaching a rendered document has to cope with
     * that render failing, and "send the mail without it" is the right answer. Letting them pass the absence
     * straight through keeps that decision from being re-made at every call site.
     */
    public EmailMessage with(EmailAttachment attachment) {
        return attachment == null ? this : new EmailMessage(to, subject, body, html, List.of(attachment));
    }
}
