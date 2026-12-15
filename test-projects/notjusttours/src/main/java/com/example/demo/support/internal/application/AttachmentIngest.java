package com.example.demo.support.internal.application;

import com.example.demo.media.MediaType;
import com.example.demo.media.UploadMediaUseCase;
import com.example.demo.support.internal.domain.MessageAttachment;
import com.example.demo.support.internal.domain.SupportException;
import com.example.demo.support.internal.domain.TicketMessage;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

/**
 * Validates and ingests a message's attachments. Each file is uploaded to the {@code media} module (private to the
 * customer, so only they and admins can fetch the bytes) and referenced by a {@link MessageAttachment} on the message,
 * in upload order. The uploads join the caller's transaction; a rollback leaves orphan blobs the media module sweeps.
 */
@Component
class AttachmentIngest {

    static final int MAX_ATTACHMENTS = 3;

    /** Longest accepted message body, in code points. Generous for a chat; bounded so a row cannot grow without limit. */
    static final int MAX_BODY_LENGTH = 10_000;
    static final long MAX_BYTES = 10L * 1024 * 1024;
    private static final Set<String> ALLOWED_MIME =
            Set.of("image/jpeg", "image/png", "image/gif", "application/pdf");
    private static final String ENTITY_TYPE = "support_message";

    private final UploadMediaUseCase media;

    AttachmentIngest(UploadMediaUseCase media) {
        this.media = media;
    }

    /**
     * A message needs a body or ≥1 attachment, within {@value #MAX_BODY_LENGTH} characters; at most
     * {@value #MAX_ATTACHMENTS} attachments, each within size + an allowed mime.
     */
    void validate(String body, List<MultipartFile> files) {
        List<MultipartFile> attachments = present(files);
        if ((body == null || body.isBlank()) && attachments.isEmpty()) {
            throw new SupportException.EmptyMessage();
        }
        // Counted in code points, not chars: an emoji-heavy message is two Java chars per symbol and would
        // otherwise be rejected at roughly half the length the limit advertises.
        if (body != null && body.codePointCount(0, body.length()) > MAX_BODY_LENGTH) {
            throw new SupportException.MessageTooLong(MAX_BODY_LENGTH);
        }
        if (attachments.size() > MAX_ATTACHMENTS) {
            throw new SupportException.TooManyAttachments(MAX_ATTACHMENTS);
        }
        for (MultipartFile file : attachments) {
            if (file.getSize() <= 0 || file.getSize() > MAX_BYTES) {
                throw new SupportException.AttachmentTooLarge(MAX_BYTES);
            }
            if (!ALLOWED_MIME.contains(mime(file))) {
                throw new SupportException.AttachmentType(String.valueOf(file.getContentType()));
            }
        }
    }

    /** Upload each (validated) file and attach it to {@code message}, private to {@code ownerUserId}. */
    void ingest(TicketMessage message, List<MultipartFile> files, UUID ownerUserId) {
        int order = 0;
        for (MultipartFile file : present(files)) {
            String mime = mime(file);
            UploadMediaUseCase.Result result = media.execute(UploadMediaUseCase.Command.builder()
                    .entityType(ENTITY_TYPE)
                    .entityId(message.id().toString())
                    .type(mime.startsWith("image/") ? MediaType.IMAGE : MediaType.FILE)
                    .access(UploadMediaUseCase.MediaAccessInput.privateTo(ownerUserId.toString()))
                    .file(file)
                    .build());
            message.attach(new MessageAttachment(result.mediaId(), filename(file), mime, file.getSize(), order++));
        }
    }

    private static List<MultipartFile> present(List<MultipartFile> files) {
        return files == null ? List.of()
                : files.stream().filter(file -> file != null && !file.isEmpty()).toList();
    }

    private static String mime(MultipartFile file) {
        String contentType = file.getContentType();
        return contentType == null ? "" : contentType.split(";")[0].trim().toLowerCase(Locale.ROOT);
    }

    private static String filename(MultipartFile file) {
        String name = file.getOriginalFilename();
        return name == null || name.isBlank() ? "attachment" : name;
    }
}
