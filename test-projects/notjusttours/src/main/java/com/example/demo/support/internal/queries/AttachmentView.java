package com.example.demo.support.internal.queries;

import com.example.demo.support.internal.domain.MessageAttachment;
import java.util.UUID;

/**
 * Read view of a message attachment. The client resolves the bytes from {@code /api/media/{mediaId}} (owner/admin
 * gated, since support attachments are private); {@code isImage} drives inline preview vs a file link.
 */
public record AttachmentView(UUID mediaId, String filename, String mimeType, boolean isImage) {

    static AttachmentView from(MessageAttachment attachment) {
        return new AttachmentView(attachment.mediaId(), attachment.filename(), attachment.mimeType(),
                attachment.isImage());
    }
}
