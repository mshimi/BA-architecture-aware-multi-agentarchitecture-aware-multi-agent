package com.example.demo.media;

import java.util.UUID;
import lombok.Builder;
import org.springframework.web.multipart.MultipartFile;

/**
 * Use case: upload a media item. A single entry point — the caller declares the {@link MediaType} it
 * expects, and the handler verifies the uploaded file matches before storing it. Images additionally
 * get their renditions generated.
 *
 * <p>The command exposes only public types plus Spring's {@link MultipartFile}; the internal domain
 * value objects are assembled by the handler.
 */
public interface UploadMediaUseCase {

    Result execute(Command command);

    /**
     * Durable fire-and-forget upload. Validates the file and writes its bytes to a fast, durable staging area
     * <em>synchronously</em>, then returns immediately; the move to final storage, the {@link Media} row and the
     * renditions all happen on a background thread (with a recovery job retrying any that don't finish).
     *
     * <p>The caller supplies the {@code mediaId} (in {@link StagingCommand}) so it can reference the media right
     * away — before the background work completes — without waiting for the media module at all. Because the
     * staged bytes are durable, a failed or interrupted background step never loses the image; there is, however,
     * a short window where the media id exists but the media is not yet queryable. Returns the supplied id.
     */
    UUID stageAsync(StagingCommand command);

    /**
     * Upload request.
     *
     * @param entityType polymorphic owner type the media belongs to (e.g. {@code "excursion"})
     * @param entityId   polymorphic owner id
     * @param type       the kind of media the caller expects to receive (validated against the file)
     * @param access     visibility + (for private media) the owning user
     * @param file       the uploaded file — carries filename, content type, size and content
     */
    @Builder
    record Command(
            String entityType,
            String entityId,
            MediaType type,
            MediaAccessInput access,
            MultipartFile file) {

        public Command {
            if (entityType == null || entityType.isBlank()) {
                throw new IllegalArgumentException("entityType must not be blank");
            }
            if (entityId == null || entityId.isBlank()) {
                throw new IllegalArgumentException("entityId must not be blank");
            }
            if (type == null) {
                throw new IllegalArgumentException("type must not be null");
            }
            if (access == null) {
                access = MediaAccessInput.publicAccess();
            }
            if (file == null || file.isEmpty()) {
                throw new IllegalArgumentException("file must not be empty");
            }
        }
    }

    /**
     * Public input describing visibility. Mapped to the module's internal access value object by the
     * handler, which enforces the privacy/owner invariant. Use the factories.
     *
     * @param privacy public or private
     * @param owner   owning user id — set for private media, null for public
     */
    record MediaAccessInput(MediaPrivacy privacy, String owner) {

        /** Public media — accessible to anyone, no owner. */
        public static MediaAccessInput publicAccess() {
            return new MediaAccessInput(MediaPrivacy.PUBLIC, null);
        }

        /** Private media — accessible only to the given owning user. */
        public static MediaAccessInput privateTo(String owner) {
            return new MediaAccessInput(MediaPrivacy.PRIVATE, owner);
        }
    }

    /** The created media's id and resolved kind. */
    record Result(UUID mediaId, MediaType type) {
    }

    /**
     * Request for {@link #stageAsync}. Mirrors {@link Command} but carries a caller-supplied {@code mediaId} (so
     * the caller can reference the media before processing completes).
     */
    @Builder
    record StagingCommand(
            UUID mediaId,
            String entityType,
            String entityId,
            MediaType type,
            MediaAccessInput access,
            MultipartFile file) {

        public StagingCommand {
            if (mediaId == null) {
                throw new IllegalArgumentException("mediaId must not be null");
            }
            if (entityType == null || entityType.isBlank()) {
                throw new IllegalArgumentException("entityType must not be blank");
            }
            if (entityId == null || entityId.isBlank()) {
                throw new IllegalArgumentException("entityId must not be blank");
            }
            if (type == null) {
                throw new IllegalArgumentException("type must not be null");
            }
            if (access == null) {
                access = MediaAccessInput.publicAccess();
            }
            if (file == null || file.isEmpty()) {
                throw new IllegalArgumentException("file must not be empty");
            }
        }
    }
}
