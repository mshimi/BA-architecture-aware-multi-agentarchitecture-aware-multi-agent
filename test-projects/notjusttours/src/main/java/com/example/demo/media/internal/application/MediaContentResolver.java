package com.example.demo.media.internal.application;

import com.example.demo.media.ImageVariant;
import com.example.demo.media.MediaPrivacy;
import com.example.demo.media.MediaType;
import com.example.demo.media.internal.domain.Media;
import com.example.demo.media.internal.domain.MediaAccess;
import com.example.demo.media.internal.domain.MediaObjectUrls;
import com.example.demo.media.internal.domain.MediaRepository;
import com.example.demo.media.internal.domain.MediaStorage;
import com.example.demo.media.internal.domain.Rendition;
import com.example.demo.media.internal.domain.StoredFile;
import java.io.InputStream;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Resolves what to answer with for a media item: enforces its {@link MediaAccess} against the requester, picks the
 * right {@link StoredFile} (an image {@link ImageVariant} rendition when asked for, else the original), and hands
 * back a descriptor holding <em>both</em> ways of delivering it — a {@code link} the browser can fetch the object
 * from directly, and a {@code body} supplier that opens the storage stream lazily.
 *
 * <p>Which one the web layer uses is decided by whether a link exists, and that is a property of the deployment, not
 * of the request: with cloud storage configured every read resolves to a link and this application stops moving
 * bytes; without it, there is never a link and it streams. Access is always checked here first either way — a link
 * is only ever minted for a requester who was already allowed to see the object.
 *
 * <p>Variant handling is forgiving: a variant only applies to images, and a not-yet-ready (or unknown) variant falls
 * back to the original rather than 404-ing. {@code exactVariant} records whether that substitution happened, so the
 * web layer can avoid caching a substitute as though it were permanent.
 */
@Service
public class MediaContentResolver {

    private final MediaRepository media;
    private final MediaStorage storage;
    private final MediaObjectUrls objectUrls;

    MediaContentResolver(MediaRepository media, MediaStorage storage, MediaObjectUrls objectUrls) {
        this.media = media;
        this.storage = storage;
        this.objectUrls = objectUrls;
    }

    /**
     * @param id        the media id
     * @param variant   the desired image size, or {@code null} for the original
     * @param requester who is asking (used to gate private media)
     * @throws NotFound     if no media has that id
     * @throws AccessDenied if the media is private and the requester is not its owner (nor an admin)
     */
    @Transactional(readOnly = true)
    public Content resolve(UUID id, ImageVariant variant, Requester requester) {
        Media item = media.findById(id).orElseThrow(() -> new NotFound(id));
        if (!canAccess(item.access(), requester)) {
            throw new AccessDenied(id);
        }
        Picked picked = pick(item, variant);
        StoredFile file = picked.file();
        MediaPrivacy privacy = item.access().privacy();
        String storageKey = file.storageKey();
        // Only the original carries a download name — a rendition is a derived thumbnail nobody saves.
        String downloadFilename = picked.exactVariant() && variant == null ? item.downloadFilename() : null;
        return new Content(file.mimeType(), file.fileSizeBytes(), privacy == MediaPrivacy.PUBLIC,
                picked.exactVariant(), downloadFilename,
                objectUrls.readLink(storageKey, privacy).orElse(null),
                () -> storage.open(storageKey));
    }

    /**
     * Resolve a <em>video</em> for byte-range streaming: enforces access, then hands back the total size plus
     * two openers — the full stream and a range opener — leaving the {@code Range} negotiation to the web layer.
     *
     * @throws NotFound     if no media has that id, or it is not a video
     * @throws AccessDenied if the video is private and the requester is not its owner (nor an admin)
     */
    @Transactional(readOnly = true)
    public VideoContent resolveVideo(UUID id, Requester requester) {
        Media item = media.findById(id).orElseThrow(() -> new NotFound(id));
        if (item.type() != MediaType.VIDEO) {
            throw new NotFound(id); // the video endpoints serve only videos
        }
        if (!canAccess(item.access(), requester)) {
            throw new AccessDenied(id);
        }
        StoredFile file = item.original();
        MediaPrivacy privacy = item.access().privacy();
        String key = file.storageKey();
        return new VideoContent(file.mimeType(), file.fileSizeBytes(), privacy == MediaPrivacy.PUBLIC,
                objectUrls.readLink(key, privacy).orElse(null),
                () -> storage.open(key),
                (start, end) -> storage.openRange(key, start, end));
    }

    /**
     * Resolve a video's <em>cover</em> (its linked poster image), applying the same forgiving variant handling as
     * {@link #resolve}. The access check runs against the video, then the poster is served.
     *
     * <p>Returns the poster's id alongside its bytes, because {@code /videos/{id}/cover} is a <em>mutable</em> URL:
     * which poster a video points at can change (auto-extraction, then an admin replacing it). So the response must
     * not be cached immutably, and the poster id is what lets the web layer offer a validator instead.
     *
     * @throws NotFound     if no media has that id, it is not a video, or it has no cover yet
     * @throws AccessDenied if the video is private and the requester may not see it
     */
    @Transactional(readOnly = true)
    public CoverContent resolveCover(UUID videoId, ImageVariant variant, Requester requester) {
        Media video = media.findById(videoId).orElseThrow(() -> new NotFound(videoId));
        if (video.type() != MediaType.VIDEO) {
            throw new NotFound(videoId);
        }
        if (!canAccess(video.access(), requester)) {
            throw new AccessDenied(videoId);
        }
        UUID posterId = video.posterImageId();
        if (posterId == null) {
            throw new NotFound(videoId); // cover not generated (yet) / undecodable — caller 404s, frontend falls back
        }
        return new CoverContent(posterId, resolve(posterId, variant, requester));
    }

    private static boolean canAccess(MediaAccess access, Requester requester) {
        return switch (access.privacy()) {
            case PUBLIC -> true;
            case PRIVATE -> requester.admin()
                    || (requester.userId() != null && requester.userId().equals(access.owner()));
        };
    }

    /**
     * Which stored object answers the request, and whether it is really what was asked for.
     *
     * <p>Asking for no variant, or for a variant of something that has none (a video, a PDF), is answered exactly by
     * the original — those responses can never change, so they are exact. Only an image whose rendition has not been
     * generated is a genuine substitution, and that one must not be cached as though it were permanent.
     */
    private static Picked pick(Media item, ImageVariant variant) {
        if (variant == null || item.type() != MediaType.IMAGE) {
            return new Picked(item.original(), true);
        }
        return item.renditions().stream()
                .filter(r -> r.variant() == variant)
                .map(Rendition::file)
                .findFirst()
                .map(file -> new Picked(file, true))
                .orElseGet(() -> new Picked(item.original(), false));
    }

    private record Picked(StoredFile file, boolean exactVariant) {
    }

    /**
     * The resolved object, and both ways of delivering it.
     *
     * @param cacheable    public media, so it may be held in shared caches at all
     * @param exactVariant this response is exactly what was requested and therefore cannot change later. False when
     *                     an image's rendition was not ready and the original was substituted — that URL will start
     *                     answering with different bytes, so it must not be cached as immutable
     * @param downloadFilename the name a browser should save this as, or {@code null} to display it in place. Set
     *                     only for documents, and only when the original itself was requested
     * @param link         where the browser may fetch the object itself, or {@code null} when this application is the
     *                     only thing that can serve it. Access has already been checked
     * @param body         opens the bytes for streaming — used when {@code link} is null
     */
    public record Content(String mimeType, long fileSizeBytes, boolean cacheable, boolean exactVariant,
                          String downloadFilename, MediaObjectUrls.MediaLink link, Supplier<InputStream> body) {

        /** Whether the caller should redirect rather than stream. */
        public boolean hasLink() {
            return link != null;
        }
    }

    /** A video's cover: the poster media's id (a cache validator, since the link can change) plus its bytes. */
    public record CoverContent(UUID posterId, Content content) {
    }

    /**
     * A resolved video: its type, total size, cacheability, a {@code link} to redirect to when the object can be
     * fetched directly, and — when it cannot — an opener for the whole object plus one for a byte range
     * {@code [start, endInclusive]}.
     *
     * <p>When a link exists there is no range negotiation to do here at all: the browser follows the redirect and
     * re-issues its own {@code Range} against the object, which is the whole point of getting a 100 MB video stream
     * out of this application.
     */
    public record VideoContent(String mimeType, long totalBytes, boolean cacheable, MediaObjectUrls.MediaLink link,
                               Supplier<InputStream> full, RangeReader range) {

        /** Whether the caller should redirect rather than negotiate ranges itself. */
        public boolean hasLink() {
            return link != null;
        }
    }

    /** Opens a bounded byte range of the resolved object. */
    @FunctionalInterface
    public interface RangeReader {
        InputStream open(long start, long endInclusive);
    }

    /** The caller's identity, reduced to what the access check needs. */
    public record Requester(String userId, boolean admin) {

        public static Requester anonymous() {
            return new Requester(null, false);
        }
    }

    /** No media exists with the requested id. */
    public static final class NotFound extends RuntimeException {
        public NotFound(UUID id) {
            super("media not found: " + id);
        }
    }

    /** The media is private and the requester may not see it. */
    public static final class AccessDenied extends RuntimeException {
        public AccessDenied(UUID id) {
            super("access denied to media: " + id);
        }
    }
}
