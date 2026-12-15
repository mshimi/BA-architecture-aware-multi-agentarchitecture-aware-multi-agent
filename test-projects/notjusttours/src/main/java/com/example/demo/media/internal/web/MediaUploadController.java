package com.example.demo.media.internal.web;

import com.example.demo.media.DirectUploadUseCase;
import com.example.demo.media.MediaType;
import com.example.demo.media.UploadMediaUseCase;
import com.example.demo.shared.web.ApiProblem;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Uploading a file straight to object storage, in two calls:
 *
 * <ul>
 *   <li>{@code POST /api/media/uploads} — say what you are about to send; get back a media id and somewhere to
 *       PUT the bytes.</li>
 *   <li>{@code POST /api/media/uploads/{id}} — say you have sent them; the object is verified and becomes real
 *       media.</li>
 * </ul>
 *
 * <p>Authenticated callers only — these are not under {@code /api/admin/**}, but only {@code GET /api/media/**} is
 * permit-all, so anything else here falls through to the global authenticated rule.
 *
 * <p><strong>What this endpoint does and does not prove.</strong> It does not check that the caller may attach
 * media to the owner they name: media cannot answer that, since ownership belongs to whichever module owns the
 * entity. That is the same position the multipart path has always been in — an upload is inert until something
 * attaches it, attaching happens through the owning module's own authorised endpoint, and anything never attached
 * is swept. What it does enforce is that the object is within the size cap and genuinely the format it claims,
 * before it is given a real address.
 *
 * <p>Begin is throttled per principal because it is the one call that mints credentials. Unlike the IP-based
 * throttle on the credential endpoints, the key here is the authenticated subject, so it cannot be sidestepped
 * with a header.
 */
@RestController
@RequestMapping("/api/media/uploads")
class MediaUploadController {

    private static final Logger log = LoggerFactory.getLogger(MediaUploadController.class);

    /** Generous for a person uploading files, far below what would be useful for minting URLs in bulk. */
    private static final int MAX_BEGINS_PER_WINDOW = 60;
    private static final Duration WINDOW = Duration.ofMinutes(1);

    private final DirectUploadUseCase directUpload;
    private final Cache<String, AtomicInteger> begins;

    MediaUploadController(DirectUploadUseCase directUpload) {
        this.directUpload = directUpload;
        this.begins = Caffeine.newBuilder()
                // entries live exactly one window, so the counter resets by expiry rather than by a scheduler
                .expireAfterWrite(WINDOW)
                .maximumSize(50_000)
                .build();
    }

    @PostMapping
    ResponseEntity<TargetResponse> begin(@RequestBody BeginRequest request, @AuthenticationPrincipal Jwt principal) {
        String caller = principal == null ? "anonymous" : principal.getSubject();
        int used = begins.get(caller, ignored -> new AtomicInteger()).incrementAndGet();
        if (used > MAX_BEGINS_PER_WINDOW) {
            log.warn("rate-limited {} upload initiations from {}", used, caller);
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                    .header("Retry-After", String.valueOf(WINDOW.toSeconds()))
                    .build();
        }

        DirectUploadUseCase.Target target = directUpload.begin(DirectUploadUseCase.BeginCommand.builder()
                .entityType(request.entityType())
                .entityId(request.entityId())
                .type(request.type())
                .access(request.privateToCaller()
                        ? UploadMediaUseCase.MediaAccessInput.privateTo(caller)
                        : UploadMediaUseCase.MediaAccessInput.publicAccess())
                .mimeType(request.mimeType())
                .sizeBytes(request.sizeBytes())
                .filename(request.filename())
                .build());

        return ResponseEntity.ok(new TargetResponse(target.mediaId(), target.uploadUrl(), target.method(),
                target.headers(), target.expiresAt()));
    }

    @PostMapping("/{id}")
    CompletedUpload complete(@PathVariable UUID id) {
        UploadMediaUseCase.Result result = directUpload.complete(new DirectUploadUseCase.CompleteCommand(id));
        return new CompletedUpload(result.mediaId(), result.type());
    }

    /**
     * @param privateToCaller make the media readable only by this caller (and admins). The owner is taken from the
     *                        authenticated principal rather than the request — a client does not get to nominate
     *                        whose private media this is
     */
    record BeginRequest(String entityType, String entityId, MediaType type, String mimeType, long sizeBytes,
                        String filename, boolean privateToCaller) {
    }

    /** Where to send the bytes. {@code headers} must be sent verbatim — they are covered by the signature. */
    record TargetResponse(UUID mediaId, URI uploadUrl, String method, Map<String, String> headers,
                          Instant expiresAt) {
    }

    record CompletedUpload(UUID mediaId, MediaType type) {
    }

    /**
     * Direct upload asked for where it is not configured. Not a client error — the client was right to ask, this
     * deployment simply takes uploads itself, and the client should post the file instead.
     */
    @ExceptionHandler(IllegalStateException.class)
    ResponseEntity<ProblemDetail> onUnavailable(IllegalStateException e) {
        return ApiProblem.response(HttpStatus.SERVICE_UNAVAILABLE, "MEDIA_DIRECT_UPLOAD_UNAVAILABLE", e.getMessage());
    }
}
