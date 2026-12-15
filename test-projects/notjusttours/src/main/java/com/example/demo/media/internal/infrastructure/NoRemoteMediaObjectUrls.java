package com.example.demo.media.internal.infrastructure;

import com.example.demo.media.MediaPrivacy;
import com.example.demo.media.internal.domain.MediaObjectUrls;
import java.util.Optional;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * {@link MediaObjectUrls} for a deployment that serves its own bytes: there is nowhere else to point a browser, so
 * every request declines.
 *
 * <p>This exists as a <em>bean</em> rather than as an absent one deliberately. Leaving the port unimplemented would
 * force every injection site into {@code ObjectProvider} or {@code Optional<>}, and the first person to inject it
 * plainly would break local startup — a trap that only fires in the environment nobody deploys. With a declining
 * adapter, wiring is ordinary constructor injection everywhere, sliced module tests always resolve, and the
 * decision "link or stream?" stays where it belongs: at the call site, on the returned value.
 */
@Component
@ConditionalOnProperty(name = "media.storage.gcs.enabled", havingValue = "false", matchIfMissing = true)
class NoRemoteMediaObjectUrls implements MediaObjectUrls {

    @Override
    public Optional<MediaLink> readLink(String storageKey, MediaPrivacy privacy) {
        return Optional.empty();
    }

    /**
     * No direct upload either: without object storage there is nowhere for a browser to PUT to, so uploads keep
     * coming through this application as multipart. Declining here is what makes the two paths interchangeable —
     * the client asks for a target, gets nothing, and posts the file instead.
     */
    @Override
    public Optional<UploadTarget> uploadTarget(String stagingKey, String mimeType) {
        return Optional.empty();
    }
}
