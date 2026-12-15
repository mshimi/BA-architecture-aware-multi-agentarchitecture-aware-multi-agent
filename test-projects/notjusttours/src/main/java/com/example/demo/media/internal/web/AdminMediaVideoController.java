package com.example.demo.media.internal.web;

import com.example.demo.media.MediaType;
import com.example.demo.media.UploadMediaUseCase;
import com.example.demo.media.internal.application.SetVideoCoverUseCase;
import java.util.UUID;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Admin endpoints for video media ({@code /api/admin/media/videos}, ROLE_ADMIN via the global admin rule):
 * <ul>
 *   <li>{@code POST /} — upload a video owned by ({@code entityType}, {@code entityId}) (e.g.
 *       {@code content}/{a section id}). The bytes stream to storage synchronously; a still-frame cover is then
 *       generated in the background. Returns the video id, immediately usable at
 *       {@code /api/media/videos/{id}} (the cover appears at {@code /cover} once ready).</li>
 *   <li>{@code POST /{id}/cover} — set/replace the cover with a supplied image (for when the auto-frame isn't
 *       wanted, or the format — e.g. WebM — couldn't be decoded). Returns the new cover id.</li>
 * </ul>
 *
 * <p>Uploaded videos are public (storefront delivery). An upload that isn't a valid video, or a cover request
 * against a non-video, maps to {@code 400}; an unknown video id on {@code /cover} maps to {@code 404}. Both come
 * from {@link MediaWebAdvice}, which — unlike the handler that used to sit here — returns the validation sentence
 * rather than an empty body, so an admin is told <em>why</em> a file was rejected.
 */
@RestController
@RequestMapping("/api/admin/media/videos")
class AdminMediaVideoController {

    private final UploadMediaUseCase uploadMedia;
    private final SetVideoCoverUseCase setVideoCover;

    AdminMediaVideoController(UploadMediaUseCase uploadMedia, SetVideoCoverUseCase setVideoCover) {
        this.uploadMedia = uploadMedia;
        this.setVideoCover = setVideoCover;
    }

    /** Upload a video for the given owner; the cover is generated asynchronously. */
    @PostMapping
    UploadedVideo upload(@RequestParam String entityType,
                         @RequestParam String entityId,
                         @RequestParam("file") MultipartFile file) {
        UUID videoId = uploadMedia.execute(UploadMediaUseCase.Command.builder()
                .entityType(entityType)
                .entityId(entityId)
                .type(MediaType.VIDEO)
                .access(UploadMediaUseCase.MediaAccessInput.publicAccess())
                .file(file)
                .build()).mediaId();
        return new UploadedVideo(videoId);
    }

    /** Replace the video's cover with a supplied image; returns the new cover id. */
    @PostMapping("/{id}/cover")
    VideoCover setCover(@PathVariable UUID id, @RequestParam("file") MultipartFile file) {
        return new VideoCover(setVideoCover.execute(new SetVideoCoverUseCase.Command(id, file)).coverImageId());
    }

    record UploadedVideo(UUID videoId) {
    }

    record VideoCover(UUID coverImageId) {
    }
}
