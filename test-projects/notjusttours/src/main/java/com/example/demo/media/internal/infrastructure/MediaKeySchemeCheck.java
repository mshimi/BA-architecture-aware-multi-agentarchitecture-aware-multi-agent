package com.example.demo.media.internal.infrastructure;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Reports, once at startup, how many media rows sit at a key their id does not derive.
 *
 * <p>This exists because the failure it detects is otherwise invisible. Storage keys are opaque to this
 * application, so an old-scheme row serves correctly through the API and nothing complains. But a client builds an
 * object's URL from the media id alone — that is what lets public media bypass this application entirely — so such
 * a row is simply unreachable to it. The result would be a scattering of broken images across the site, no errors
 * on either side, and nothing to point at.
 *
 * <p>Deliberately a count and a warning rather than a repair. Rewriting keys means copying objects and updating
 * rows, which is not something to do unprompted at startup; and if the count is zero, as it is for any deployment
 * that has only ever run the current scheme, no tool needed writing at all.
 */
@Component
class MediaKeySchemeCheck {

    private static final Logger log = LoggerFactory.getLogger(MediaKeySchemeCheck.class);

    private final MediaJpaRepository media;

    MediaKeySchemeCheck(MediaJpaRepository media) {
        this.media = media;
    }

    @EventListener(ApplicationReadyEvent.class)
    void reportKeySchemeDrift() {
        long stale;
        try {
            stale = media.countOriginalsNotAtTheirDerivedKey();
        } catch (RuntimeException e) {
            // A diagnostic must never be the reason a deployment fails to come up.
            log.warn("media: could not check storage-key drift", e);
            return;
        }

        if (stale > 0) {
            log.warn("""
                    media: {} original object(s) are stored at a key that is not derived from their media id. \
                    They still serve through /api/media/**, but a client composing a CDN URL from the id alone \
                    cannot reach them — expect scattered broken images for exactly those items. Re-key them \
                    (copy the object to {public|private}/{mediaId}/original and update the row) or keep those \
                    surfaces on the API path.""", stale);
        }
    }
}
