package com.example.demo.catalog.internal.application.usecases.excursion.adminnotes;

import com.example.demo.catalog.internal.domain.adminnotes.ExcursionAdminDocument;
import com.example.demo.catalog.internal.domain.excursion.ExcursionException;
import com.example.demo.security.UserRole;
import com.example.demo.media.MediaType;
import com.example.demo.media.UploadMediaUseCase;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

/**
 * Validates and ingests one admin document (the shape of support's {@code AttachmentIngest}). The bytes go
 * to the {@code media} module PRIVATE to the uploading admin — {@code MediaContentResolver} serves PRIVATE
 * media to any admin and to nobody else, which is exactly this library's audience. The upload joins the
 * caller's transaction; a rollback after upload leaves orphan blobs, which is why callers validate (and
 * 404-check the excursion) BEFORE ingesting — the same accepted trade as support.
 */
@Component
class ExcursionDocumentIngest {

    /** Documents are streamed, never decoded — matches the media module's FILE cap. */
    static final long MAX_DOCUMENT_BYTES = 20L * 1024 * 1024;

    /** Images are decoded for renditions — matches the media module's tighter IMAGE cap. */
    static final long MAX_IMAGE_BYTES = 15L * 1024 * 1024;

    /**
     * What the library accepts: the supplier's official material — pictures, PDF, Word, Excel (modern +
     * legacy). Checked here so a refusal is a clean catalog 400 with a message, not media's
     * IllegalArgumentException. Note: browsers sometimes send legacy .doc/.xls as application/octet-stream —
     * deliberately NOT allowlisted; the admin re-saves as .docx/.xlsx.
     */
    private static final Set<String> ALLOWED_MIME = Set.of(
            "image/jpeg", "image/png", "image/gif",
            "application/pdf",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "application/vnd.ms-excel",
            "application/msword");

    private static final String ENTITY_TYPE = "excursion_admin_document";

    private final UploadMediaUseCase media;

    ExcursionDocumentIngest(UploadMediaUseCase media) {
        this.media = media;
    }

    /** Refuse an empty, oversize, or foreign-typed file before any bytes move. */
    void validate(MultipartFile file) {
        if (file == null || file.isEmpty() || file.getSize() <= 0) {
            throw new ExcursionException.AdminDocumentRejected("the file is empty");
        }
        String mime = mime(file);
        if (!ALLOWED_MIME.contains(mime)) {
            throw new ExcursionException.AdminDocumentRejected(
                    "files of type " + (mime.isBlank() ? "unknown" : mime)
                            + " are not accepted — upload an image, PDF, Word or Excel file");
        }
        long cap = mime.startsWith("image/") ? MAX_IMAGE_BYTES : MAX_DOCUMENT_BYTES;
        if (file.getSize() > cap) {
            throw new ExcursionException.AdminDocumentRejected(
                    "the file is too large (" + file.getSize() + " bytes; max " + cap + ")");
        }
    }

    /** Upload the (validated) file and return the document row referencing it. */
    ExcursionAdminDocument ingest(UUID excursionId, MultipartFile file, UserRole.AdminRole admin) {
        String mime = mime(file);
        UploadMediaUseCase.Result result = media.execute(UploadMediaUseCase.Command.builder()
                .entityType(ENTITY_TYPE)
                .entityId(excursionId.toString())
                .type(mime.startsWith("image/") ? MediaType.IMAGE : MediaType.FILE)
                // Private to the uploader in the media model, but readable by EVERY admin via the
                // resolver's admin bypass — "private to the admin group" in effect.
                .access(UploadMediaUseCase.MediaAccessInput.privateTo(admin.id().toString()))
                .file(file)
                .build());
        return ExcursionAdminDocument.of(excursionId, result.mediaId(), filename(file), mime,
                file.getSize(), admin.id(), authorName(admin));
    }

    /** The acting admin's display name, denormalized onto rows (module boundary — no admins join). */
    static String authorName(UserRole.AdminRole admin) {
        String name = admin.displayName();
        return name == null || name.isBlank() ? admin.email() : name;
    }

    private static String mime(MultipartFile file) {
        String contentType = file.getContentType();
        return contentType == null ? "" : contentType.split(";")[0].trim().toLowerCase(Locale.ROOT);
    }

    private static String filename(MultipartFile file) {
        String name = file.getOriginalFilename();
        String safe = name == null || name.isBlank() ? "document" : name;
        return safe.length() > 255 ? safe.substring(safe.length() - 255) : safe;
    }
}
