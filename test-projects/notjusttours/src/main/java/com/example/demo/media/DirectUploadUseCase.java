package com.example.demo.media;

import java.net.URI;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import lombok.Builder;

/**
 * Use case: upload a file straight to object storage, without its bytes passing through this application.
 *
 * <p>Two steps. {@link #begin} reserves a media id and hands back somewhere to PUT the bytes; the client uploads;
 * {@link #complete} verifies what actually arrived and turns it into real media. Anything begun and never
 * completed is swept by a storage lifecycle rule, so an abandoned upload costs nothing and needs no bookkeeping.
 *
 * <p><strong>Why this exists.</strong> A multipart upload is bounded by whatever the platform in front of this
 * application accepts, and that limit is well below the 100 MB a video may be — so on managed infrastructure the
 * ordinary upload path simply does not work for video. It also spends a request thread and a full copy of the file
 * on being a pipe.
 *
 * <p><strong>Where the trust boundary is.</strong> Beginning an upload is open to any authenticated caller and
 * proves nothing about the owner it names — media cannot authorise {@code (entityType, entityId)}, because
 * ownership belongs to the module that owns the entity. That is unchanged from the multipart path: an upload is
 * harmless until something attaches it, and attaching goes through the owning module's own authorised endpoint.
 * Media that is never attached is swept. What {@link #complete} does guarantee is that the object is what it
 * claims to be — the right size, and genuinely the declared format — before it is given a real address.
 */
public interface DirectUploadUseCase {

    /**
     * Reserve a media id and mint somewhere to send the bytes.
     *
     * @throws IllegalArgumentException if the type or size is not acceptable
     * @throws IllegalStateException    if this deployment has no object storage to upload to
     */
    Target begin(BeginCommand command);

    /**
     * Verify the uploaded object and materialise it as media.
     *
     * @throws IllegalArgumentException if nothing was uploaded, or it is the wrong size or not the declared format
     */
    UploadMediaUseCase.Result complete(CompleteCommand command);

    /**
     * @param entityType polymorphic owner type the media will belong to (e.g. {@code "excursion"})
     * @param entityId   polymorphic owner id
     * @param type       the kind of media being uploaded
     * @param access     visibility + (for private media) the owning user
     * @param mimeType   the content type the client says it will send — bound into the upload URL, and checked
     *                   against the bytes on completion
     * @param sizeBytes  the size the client says it will send, so an over-cap upload is refused before it happens
     *                   rather than after; the real size is checked on completion regardless
     * @param filename   the original filename, kept for documents so they download as themselves
     */
    @Builder
    record BeginCommand(
            String entityType,
            String entityId,
            MediaType type,
            UploadMediaUseCase.MediaAccessInput access,
            String mimeType,
            long sizeBytes,
            String filename) {

        public BeginCommand {
            if (entityType == null || entityType.isBlank()) {
                throw new IllegalArgumentException("entityType must not be blank");
            }
            if (entityId == null || entityId.isBlank()) {
                throw new IllegalArgumentException("entityId must not be blank");
            }
            if (type == null) {
                throw new IllegalArgumentException("type must not be null");
            }
            if (mimeType == null || mimeType.isBlank()) {
                throw new IllegalArgumentException("mimeType must not be blank");
            }
            if (access == null) {
                access = UploadMediaUseCase.MediaAccessInput.publicAccess();
            }
        }
    }

    /** @param mediaId the id {@link #begin} returned */
    record CompleteCommand(UUID mediaId) {

        public CompleteCommand {
            if (mediaId == null) {
                throw new IllegalArgumentException("mediaId must not be null");
            }
        }
    }

    /**
     * Where to send the bytes, and the id they will belong to.
     *
     * <p>The id is usable immediately as a reference, but the media does not exist until {@link #complete} is
     * called — so nothing should try to display it before then.
     *
     * @param headers headers the upload request must carry verbatim; they are covered by the signature
     */
    record Target(UUID mediaId, URI uploadUrl, String method, Map<String, String> headers, Instant expiresAt) {
    }
}
