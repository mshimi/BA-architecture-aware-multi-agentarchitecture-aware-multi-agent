package com.example.demo.media.internal.application;

import com.example.demo.media.ImageVariant;
import com.example.demo.media.PublicMediaQueries;
import com.example.demo.shared.annotations.Queries;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Serves {@link PublicMediaQueries} from {@link MediaContentResolver} — the same resolution the HTTP endpoint uses,
 * minus the HTTP.
 *
 * <p>Two things make this safe to call from another module's request path:
 *
 * <ul>
 *   <li><strong>It asks as nobody.</strong> {@link MediaContentResolver.Requester#anonymous()} means private media
 *       raises {@code AccessDenied}, which becomes an empty answer here. The privacy rule is the resolver's, not a
 *       second copy of it living in this class.</li>
 *   <li><strong>It refuses to read something large.</strong> The size is known from the media row before a single
 *       byte is opened, so a logo id pointing at a 40 MB original is declined rather than pulled into the heap of
 *       an instance that has little to spare.</li>
 * </ul>
 *
 * <p>The bytes are read fully into an array on purpose: every caller embeds them into a document it is composing,
 * so a stream would only be copied at the other end, and holding the stream open across a render would pin a
 * storage connection for the duration.
 */
@Queries
class PublicMediaQueriesHandler implements PublicMediaQueries {

    private static final Logger log = LoggerFactory.getLogger(PublicMediaQueriesHandler.class);

    /**
     * The largest object this port will materialise. Comfortably above any logo or letterhead — the intended use —
     * and far below anything that would threaten the heap. A caller wanting something bigger wants a stream, and
     * should be given a different port rather than a larger number here.
     */
    static final long MAX_BYTES = 2L * 1024 * 1024;

    private final MediaContentResolver resolver;

    PublicMediaQueriesHandler(MediaContentResolver resolver) {
        this.resolver = resolver;
    }

    @Override
    public Optional<MediaBytes> publicBytes(UUID id, ImageVariant variant) {
        if (id == null) {
            return Optional.empty();
        }
        MediaContentResolver.Content content;
        try {
            content = resolver.resolve(id, variant, MediaContentResolver.Requester.anonymous());
        } catch (MediaContentResolver.NotFound | MediaContentResolver.AccessDenied absent) {
            return Optional.empty();
        }

        if (content.fileSizeBytes() > MAX_BYTES) {
            log.warn("media {} is {} bytes, over the {}-byte ceiling for in-process reads — refusing",
                    id, content.fileSizeBytes(), MAX_BYTES);
            return Optional.empty();
        }

        try (InputStream in = content.body().get()) {
            return Optional.of(new MediaBytes(in.readAllBytes(), content.mimeType()));
        } catch (IOException e) {
            throw new UncheckedIOException("media: failed to read " + id + " for an in-process caller", e);
        }
    }
}
