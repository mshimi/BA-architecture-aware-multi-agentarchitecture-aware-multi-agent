package com.example.demo.media.internal.domain;

import com.example.demo.media.MediaType;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * What this system accepts as an upload: which content types, and how large.
 *
 * <p>Extracted so the two upload paths cannot drift apart. A file posted as multipart and the same file sent
 * straight to object storage have to be judged identically — if the direct route were even slightly more
 * permissive, it would simply become the way to get past the rules.
 *
 * <p>The type is checked twice, deliberately, and the two checks are not the same. Here it is the <em>label</em>
 * that is checked, up front, so a caller is refused before anything is transferred. Whether the bytes really are
 * that format is a separate question, answered by {@link ContentSignatures} once they have arrived.
 */
@Component
public class UploadLimits {

    /** Images are decoded in-heap for renditions — this bounds that buffer, so it stays deliberately tight. */
    public static final long MAX_IMAGE_BYTES = 15L * 1024 * 1024;

    /**
     * Documents are streamed, never decoded, so they get a little more headroom — sized to fit
     * {@code spring.servlet.multipart.max-file-size=20MB} exactly ({@link #validateSize} uses {@code >}).
     */
    public static final long MAX_FILE_BYTES = 20L * 1024 * 1024;

    /** Video is the reason direct upload exists — this is well past what a request body can carry. */
    public static final long MAX_VIDEO_BYTES = 100L * 1024 * 1024;

    private static final Set<String> ALLOWED_IMAGE_MIMES = Set.of("image/jpeg", "image/png", "image/gif");
    private static final Set<String> ALLOWED_VIDEO_MIMES = Set.of("video/mp4", "video/webm", "video/quicktime");

    /** PDF plus the four Office formats the admin document library accepts (modern + legacy Word/Excel). */
    private static final Set<String> ALLOWED_FILE_MIMES = Set.of(
            "application/pdf",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "application/vnd.ms-excel",
            "application/msword");

    /** Both checks together, for a caller that knows the type and size up front. */
    public void validate(MediaType type, String mimeType, long sizeBytes) {
        validateType(type, mimeType);
        validateSize(type, sizeBytes);
    }

    /** That the declared content type is one this system accepts for {@code type}. */
    public void validateType(MediaType type, String mimeType) {
        Set<String> allowed = switch (type) {
            case IMAGE -> ALLOWED_IMAGE_MIMES;
            case VIDEO -> ALLOWED_VIDEO_MIMES;
            case FILE -> ALLOWED_FILE_MIMES;
        };
        if (mimeType == null || !allowed.contains(mimeType)) {
            throw new IllegalArgumentException("File of type " + mimeType + " is not a valid " + type + " upload");
        }
    }

    /** That the object is within the cap for its kind. */
    public void validateSize(MediaType type, long sizeBytes) {
        long cap = capFor(type);
        if (sizeBytes > cap) {
            throw new IllegalArgumentException("File too large: " + sizeBytes + " bytes (max " + cap + ")");
        }
    }

    /** The byte ceiling for a kind of media. */
    public long capFor(MediaType type) {
        return switch (type) {
            case VIDEO -> MAX_VIDEO_BYTES;
            case IMAGE -> MAX_IMAGE_BYTES;
            case FILE -> MAX_FILE_BYTES;
        };
    }
}
