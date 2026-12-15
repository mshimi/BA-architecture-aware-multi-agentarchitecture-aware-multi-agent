package com.example.demo.email.domain;

/**
 * A file travelling with an outbound email.
 *
 * <p>Added for the booking confirmation's travel voucher, and worth being explicit about why a mail carries the
 * document at all when the storefront can render it on demand: the attachment is the <strong>record of what the
 * customer was told at the moment they booked</strong>. The download is deliberately live — it reflects a pickup
 * time announced yesterday — so nothing else preserves the original. A mailbox does.
 *
 * <p>The bytes are held rather than streamed because a message is composed, handed to a sender and forgotten; a
 * stream would have to outlive the composition and stay open across an SMTP dial-out. Attachments here are
 * documents, tens of kilobytes, not media.
 *
 * @param filename    the name the recipient's client should show and save under
 * @param contentType the MIME type, e.g. {@code application/pdf}
 * @param content     the bytes
 */
public record EmailAttachment(String filename, String contentType, byte[] content) {

    public EmailAttachment {
        if (filename == null || filename.isBlank()) {
            throw new IllegalArgumentException("email: an attachment needs a filename");
        }
        if (contentType == null || contentType.isBlank()) {
            throw new IllegalArgumentException("email: an attachment needs a content type");
        }
        if (content == null || content.length == 0) {
            throw new IllegalArgumentException("email: an empty attachment is not worth sending");
        }
    }

    /** The size, for the sender's log line — an attachment that is wrong is usually wrong by size. */
    public int sizeBytes() {
        return content.length;
    }
}
