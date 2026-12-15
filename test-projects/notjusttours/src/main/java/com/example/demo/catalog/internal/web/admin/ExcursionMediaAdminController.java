package com.example.demo.catalog.internal.web.admin;

import com.example.demo.catalog.internal.application.usecases.excursion.media.AddImageUseCase;
import com.example.demo.catalog.internal.application.usecases.excursion.media.AddVideoUseCase;
import com.example.demo.catalog.internal.application.usecases.excursion.media.AttachVideoUseCase;
import com.example.demo.catalog.internal.application.usecases.excursion.media.RemoveImageUseCase;
import com.example.demo.catalog.internal.application.usecases.excursion.media.RemoveVideoUseCase;
import com.example.demo.catalog.internal.application.usecases.excursion.media.ReorderGalleryUseCase;
import com.example.demo.catalog.internal.application.usecases.excursion.media.ReorderImageUseCase;
import com.example.demo.catalog.internal.application.usecases.excursion.media.ReorderVideoUseCase;
import com.example.demo.catalog.internal.application.usecases.excursion.media.ReorderVideosUseCase;
import com.example.demo.catalog.internal.application.usecases.excursion.media.SetCoverImageUseCase;
import com.example.demo.catalog.internal.web.ExcursionEdits;
import com.example.demo.catalog.internal.web.inputs.ReorderMediaRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import java.util.List;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Admin API for an excursion's media ({@code /api/admin/excursions/{id}/media}; ROLE_ADMIN): upload an image /
 * video (multipart, owned by the excursion), reorder, set the cover, or remove.
 */
@RestController
@RequestMapping("/api/admin/excursions/{id}/media")
class ExcursionMediaAdminController {

    private final AddImageUseCase addImage;
    private final ReorderImageUseCase reorderImage;
    private final ReorderGalleryUseCase reorderGallery;
    private final SetCoverImageUseCase setCoverImage;
    private final RemoveImageUseCase removeImage;
    private final AddVideoUseCase addVideo;
    private final AttachVideoUseCase attachVideo;
    private final ReorderVideoUseCase reorderVideo;
    private final ReorderVideosUseCase reorderVideos;
    private final RemoveVideoUseCase removeVideo;

    ExcursionMediaAdminController(
            AddImageUseCase addImage, ReorderImageUseCase reorderImage, ReorderGalleryUseCase reorderGallery,
            SetCoverImageUseCase setCoverImage, RemoveImageUseCase removeImage, AddVideoUseCase addVideo,
            AttachVideoUseCase attachVideo, ReorderVideoUseCase reorderVideo, ReorderVideosUseCase reorderVideos,
            RemoveVideoUseCase removeVideo) {
        this.addImage = addImage;
        this.reorderImage = reorderImage;
        this.reorderGallery = reorderGallery;
        this.setCoverImage = setCoverImage;
        this.removeImage = removeImage;
        this.addVideo = addVideo;
        this.attachVideo = attachVideo;
        this.reorderVideo = reorderVideo;
        this.reorderVideos = reorderVideos;
        this.removeVideo = removeVideo;
    }

    @PostMapping(value = "/images", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    ResponseEntity<Void> uploadImage(@PathVariable UUID id, @RequestPart("file") MultipartFile file) {
        return ExcursionEdits.noContent(addImage.execute(new AddImageUseCase.Command(id, null, file)));
    }

    @PatchMapping("/images/{mediaId}/priority")
    ResponseEntity<Void> reorderImage(
            @PathVariable UUID id, @PathVariable UUID mediaId, @Valid @RequestBody ReorderMediaRequest request) {
        return ExcursionEdits.noContent(reorderImage.execute(
                new ReorderImageUseCase.Command(id, null, mediaId, request.priority())));
    }

    /** Re-sequence the whole gallery in one call: the ids get priorities 0..n-1 in list order (all-or-nothing). */
    @PatchMapping("/images/order")
    ResponseEntity<Void> reorderGallery(@PathVariable UUID id, @Valid @RequestBody ReorderAllRequest request) {
        return ExcursionEdits.noContent(reorderGallery.execute(
                new ReorderGalleryUseCase.Command(id, null, request.mediaIds())));
    }

    @PutMapping("/images/{mediaId}/cover")
    ResponseEntity<Void> setCover(@PathVariable UUID id, @PathVariable UUID mediaId) {
        return ExcursionEdits.noContent(setCoverImage.execute(new SetCoverImageUseCase.Command(id, null, mediaId)));
    }

    @DeleteMapping("/images/{mediaId}")
    ResponseEntity<Void> deleteImage(@PathVariable UUID id, @PathVariable UUID mediaId) {
        return ExcursionEdits.noContent(removeImage.execute(new RemoveImageUseCase.Command(id, null, mediaId)));
    }

    @PostMapping(value = "/videos", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    ResponseEntity<Void> uploadVideo(@PathVariable UUID id, @RequestPart("file") MultipartFile file) {
        return ExcursionEdits.noContent(addVideo.execute(new AddVideoUseCase.Command(id, null, file)));
    }

    /**
     * Attach a video whose bytes were uploaded straight to object storage.
     *
     * <p>The counterpart to the multipart upload above. Needed because a video is larger than the request body a
     * managed platform accepts, so that route is unavailable in production — the client uploads via
     * {@code /api/media/uploads} and then attaches the resulting id here.
     */
    @PostMapping("/videos/{mediaId}")
    ResponseEntity<Void> attachVideo(@PathVariable UUID id, @PathVariable UUID mediaId) {
        return ExcursionEdits.noContent(attachVideo.execute(
                new AttachVideoUseCase.Command(id, null, mediaId)));
    }

    @PatchMapping("/videos/{mediaId}/priority")
    ResponseEntity<Void> reorderVideo(
            @PathVariable UUID id, @PathVariable UUID mediaId, @Valid @RequestBody ReorderMediaRequest request) {
        return ExcursionEdits.noContent(reorderVideo.execute(
                new ReorderVideoUseCase.Command(id, null, mediaId, request.priority())));
    }

    /** Re-sequence all videos in one call: the ids get priorities 0..n-1 in list order (all-or-nothing). */
    @PatchMapping("/videos/order")
    ResponseEntity<Void> reorderVideos(@PathVariable UUID id, @Valid @RequestBody ReorderAllRequest request) {
        return ExcursionEdits.noContent(reorderVideos.execute(
                new ReorderVideosUseCase.Command(id, null, request.mediaIds())));
    }

    @DeleteMapping("/videos/{mediaId}")
    ResponseEntity<Void> deleteVideo(@PathVariable UUID id, @PathVariable UUID mediaId) {
        return ExcursionEdits.noContent(removeVideo.execute(new RemoveVideoUseCase.Command(id, null, mediaId)));
    }

    /** The full new order — every id currently in the collection, first = highest priority (0). */
    record ReorderAllRequest(@NotEmpty List<UUID> mediaIds) {
    }
}
