package com.example.demo.media.internal.web;

import com.example.demo.media.ImageVariant;
import com.example.demo.media.internal.application.MediaContentResolver;
import com.example.demo.media.internal.domain.ContentDispositions;
import java.time.Instant;
import java.util.UUID;
import org.springframework.core.io.InputStreamResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Serves media over {@code GET /api/media/{id}}. An optional {@code ?variant=THUMBNAIL|MEDIUM|LARGE} selects a
 * derived image size (falling back to the original when the rendition isn't ready or the media isn't an image).
 * Public media is openly readable; private media is answered only to its owner (or an admin).
 *
 * <p>Answers one of two ways, depending on whether object storage can hand the browser a URL of its own:
 *
 * <ul>
 *   <li><strong>Redirect.</strong> With cloud storage configured, this returns {@code 302} to the object — the plain
 *       CDN URL for public media, a short-lived signed URL for private — and no bytes pass through here at all. The
 *       access check still runs first: a signed URL is only ever minted for a requester already entitled to it.</li>
 *   <li><strong>Stream.</strong> Otherwise the bytes are copied from storage to the response, which is what
 *       development does.</li>
 * </ul>
 *
 * <p>This endpoint stays the addressable, always-correct URL for any media whatever the deployment. Public media
 * normally bypasses it entirely — a client composes the CDN URL straight from the media id — so what mostly arrives
 * here is private media and anything not yet migrated to composing its own URLs.
 *
 * <p>Byte resolution and the access check live in {@link MediaContentResolver}; error mapping in
 * {@link MediaWebAdvice}. This adapter only chooses a response shape and its caching.
 */
@RestController
@RequestMapping("/api/media")
class MediaController {

    private final MediaContentResolver resolver;

    MediaController(MediaContentResolver resolver) {
        this.resolver = resolver;
    }

    @GetMapping("/{id}")
    ResponseEntity<Resource> get(@PathVariable UUID id,
                                 @RequestParam(value = "variant", required = false) ImageVariant variant,
                                 @AuthenticationPrincipal Jwt principal) {
        MediaContentResolver.Content content = resolver.resolve(id, variant, MediaRequesters.from(principal));

        if (content.hasLink()) {
            return ResponseEntity.status(HttpStatus.FOUND)
                    .location(content.link().url())
                    .cacheControl(MediaCachePolicy.forRedirect(content, Instant.now()))
                    .build();
        }

        ResponseEntity.BodyBuilder response = ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(content.mimeType()))
                .contentLength(content.fileSizeBytes())
                .cacheControl(MediaCachePolicy.forContent(content));

        // Documents download under their original name instead of rendering inline under a UUID. The redirect path
        // gets the same treatment from the object's own stored metadata, so both behave alike.
        String disposition = ContentDispositions.forObject(content.mimeType(), content.downloadFilename());
        if (disposition != null) {
            response.header(HttpHeaders.CONTENT_DISPOSITION, disposition);
        }

        return response.body(new InputStreamResource(content.body().get()));
    }
}
