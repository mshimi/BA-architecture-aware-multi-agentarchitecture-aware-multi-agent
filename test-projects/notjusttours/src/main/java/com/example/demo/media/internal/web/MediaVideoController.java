package com.example.demo.media.internal.web;

import com.example.demo.media.ImageVariant;
import com.example.demo.media.internal.application.MediaContentResolver;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.core.io.InputStreamResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpRange;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.request.WebRequest;

/**
 * Serves video media by byte range so the browser streams it progressively (like a {@code <video>} tag with a
 * seek bar), never downloading the whole file up front:
 * <ul>
 *   <li>{@code GET /api/media/videos/{id}} — the video stream. Honours the {@code Range} header: a ranged
 *       request gets {@code 206 Partial Content} with just that slice; a range-less request gets the whole
 *       object plus {@code Accept-Ranges: bytes} so the player knows it may range next.</li>
 *   <li>{@code GET /api/media/videos/{id}/cover} — the linked poster image (the frame shown before play);
 *       {@code ?variant=THUMBNAIL|MEDIUM|LARGE} selects a rendition. 404 until the cover exists.</li>
 * </ul>
 *
 * <p>Both endpoints answer with a {@code 302} to the object instead, when storage can hand the browser a URL of its
 * own — which for video is the whole point, since a 100 MB stream then never touches this process and the browser
 * ranges directly against the object.
 *
 * <p>Openly reachable ({@code GET /api/media/**} is permit-all); private video is still gated to its owner/an admin
 * by {@link MediaContentResolver}, and a signed URL is only minted after that check passes. This adapter negotiates
 * {@code Range}, picks a response shape and maps the result to HTTP; errors come from {@link MediaWebAdvice}.
 */
@RestController
@RequestMapping("/api/media/videos")
class MediaVideoController {

    private final MediaContentResolver resolver;

    MediaVideoController(MediaContentResolver resolver) {
        this.resolver = resolver;
    }

    @GetMapping("/{id}")
    ResponseEntity<Resource> stream(@PathVariable UUID id,
                                    @RequestHeader(value = HttpHeaders.RANGE, required = false) String rangeHeader,
                                    @AuthenticationPrincipal Jwt principal) {
        MediaContentResolver.VideoContent video = resolver.resolveVideo(id, MediaRequesters.from(principal));
        CacheControl cacheControl = MediaCachePolicy.forVideo(video, Instant.now());

        // When the object can be fetched directly there is no range negotiation to do here: the browser follows the
        // redirect and re-issues its own Range against storage, which is the entire point of getting a 100 MB video
        // out of this process. Any Range header on this request is simply not ours to answer.
        if (video.hasLink()) {
            return ResponseEntity.status(HttpStatus.FOUND)
                    .location(video.link().url())
                    .cacheControl(cacheControl)
                    .build();
        }

        long total = video.totalBytes();
        MediaType contentType = MediaType.parseMediaType(video.mimeType());
        List<HttpRange> ranges = parseRanges(rangeHeader);
        if (ranges.isEmpty()) {
            return ResponseEntity.ok()
                    .contentType(contentType)
                    .contentLength(total)
                    .cacheControl(cacheControl)
                    .header(HttpHeaders.ACCEPT_RANGES, "bytes")
                    .body(new InputStreamResource(video.full().get()));
        }

        // Honour the first range only (single-range is what media players send; multipart/byteranges is exotic).
        HttpRange first = ranges.get(0);
        long start = first.getRangeStart(total);
        long end = first.getRangeEnd(total);
        if (start >= total || end < start) {
            return ResponseEntity.status(HttpStatus.REQUESTED_RANGE_NOT_SATISFIABLE)
                    .header(HttpHeaders.ACCEPT_RANGES, "bytes")
                    .header(HttpHeaders.CONTENT_RANGE, "bytes */" + total)
                    .build();
        }
        long length = end - start + 1;
        return ResponseEntity.status(HttpStatus.PARTIAL_CONTENT)
                .contentType(contentType)
                .contentLength(length)
                .cacheControl(cacheControl)
                .header(HttpHeaders.ACCEPT_RANGES, "bytes")
                .header(HttpHeaders.CONTENT_RANGE, "bytes " + start + "-" + end + "/" + total)
                .body(new InputStreamResource(video.range().open(start, end)));
    }

    /**
     * The cover is the one media URL whose target legitimately changes — a video's poster is extracted
     * asynchronously and can later be replaced by an admin. So it is cached briefly and validated against the poster
     * id: a client that already holds the current poster gets a 304 and no bytes, and a replaced cover propagates on
     * the next revalidation instead of never.
     */
    @GetMapping("/{id}/cover")
    ResponseEntity<Resource> cover(@PathVariable UUID id,
                                   @RequestParam(value = "variant", required = false) ImageVariant variant,
                                   @AuthenticationPrincipal Jwt principal,
                                   WebRequest request) {
        MediaContentResolver.CoverContent cover = resolver.resolveCover(id, variant, MediaRequesters.from(principal));
        MediaContentResolver.Content content = cover.content();

        String eTag = "\"" + cover.posterId() + (variant == null ? "" : "-" + variant) + "\"";
        if (request.checkNotModified(eTag)) {
            return null; // checkNotModified has already set 304 + the validator on the response
        }
        CacheControl cacheControl = MediaCachePolicy.forCover(content, Instant.now());

        if (content.hasLink()) {
            return ResponseEntity.status(HttpStatus.FOUND)
                    .location(content.link().url())
                    .cacheControl(cacheControl)
                    .eTag(eTag)
                    .build();
        }

        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(content.mimeType()))
                .contentLength(content.fileSizeBytes())
                .cacheControl(cacheControl)
                .eTag(eTag)
                .body(new InputStreamResource(content.body().get()));
    }

    /** Parse the {@code Range} header; a missing or malformed one means "no range" — serve the whole object. */
    private static List<HttpRange> parseRanges(String rangeHeader) {
        if (rangeHeader == null || rangeHeader.isBlank()) {
            return List.of();
        }
        try {
            return HttpRange.parseRanges(rangeHeader);
        } catch (IllegalArgumentException malformed) {
            return List.of();
        }
    }
}
