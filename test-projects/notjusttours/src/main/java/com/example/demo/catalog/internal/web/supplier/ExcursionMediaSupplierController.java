package com.example.demo.catalog.internal.web.supplier;

import com.example.demo.catalog.internal.application.usecases.excursion.media.AddImageUseCase;
import com.example.demo.catalog.internal.application.usecases.excursion.media.AddVideoUseCase;
import com.example.demo.catalog.internal.application.usecases.excursion.media.AttachVideoUseCase;
import com.example.demo.catalog.internal.application.usecases.excursion.media.RemoveImageUseCase;
import com.example.demo.catalog.internal.application.usecases.excursion.media.RemoveVideoUseCase;
import com.example.demo.catalog.internal.application.usecases.excursion.media.ReorderImageUseCase;
import com.example.demo.catalog.internal.application.usecases.excursion.media.ReorderVideoUseCase;
import com.example.demo.catalog.internal.application.usecases.excursion.media.SetCoverImageUseCase;
import com.example.demo.catalog.internal.web.ExcursionEdits;
import com.example.demo.catalog.internal.web.inputs.ReorderMediaRequest;
import com.example.demo.security.CurrentSupplier;
import com.example.demo.security.UserRole;
import jakarta.validation.Valid;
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
 * Supplier API for the media of the caller's own excursion ({@code /api/supplier/excursions/{id}/media};
 * ROLE_SUPPLIER). Foreign excursion → {@code 404}.
 */
@RestController
@RequestMapping("/api/supplier/excursions/{id}/media")
class ExcursionMediaSupplierController {

    private final AddImageUseCase addImage;
    private final ReorderImageUseCase reorderImage;
    private final SetCoverImageUseCase setCoverImage;
    private final RemoveImageUseCase removeImage;
    private final AddVideoUseCase addVideo;
    private final AttachVideoUseCase attachVideo;
    private final ReorderVideoUseCase reorderVideo;
    private final RemoveVideoUseCase removeVideo;

    ExcursionMediaSupplierController(
            AddImageUseCase addImage, ReorderImageUseCase reorderImage, SetCoverImageUseCase setCoverImage,
            RemoveImageUseCase removeImage, AddVideoUseCase addVideo, AttachVideoUseCase attachVideo, ReorderVideoUseCase reorderVideo,
            RemoveVideoUseCase removeVideo) {
        this.addImage = addImage;
        this.reorderImage = reorderImage;
        this.setCoverImage = setCoverImage;
        this.removeImage = removeImage;
        this.addVideo = addVideo;
        this.attachVideo = attachVideo;
        this.reorderVideo = reorderVideo;
        this.removeVideo = removeVideo;
    }

    @PostMapping(value = "/images", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    ResponseEntity<Void> uploadImage(
            @PathVariable UUID id, @RequestPart("file") MultipartFile file,
            @CurrentSupplier UserRole.SupplierRole supplier) {
        return ExcursionEdits.noContent(addImage.execute(new AddImageUseCase.Command(id, supplier.supplierId(), file)));
    }

    @PatchMapping("/images/{mediaId}/priority")
    ResponseEntity<Void> reorderImage(
            @PathVariable UUID id, @PathVariable UUID mediaId, @Valid @RequestBody ReorderMediaRequest request,
            @CurrentSupplier UserRole.SupplierRole supplier) {
        return ExcursionEdits.noContent(reorderImage.execute(
                new ReorderImageUseCase.Command(id, supplier.supplierId(), mediaId, request.priority())));
    }

    @PutMapping("/images/{mediaId}/cover")
    ResponseEntity<Void> setCover(
            @PathVariable UUID id, @PathVariable UUID mediaId, @CurrentSupplier UserRole.SupplierRole supplier) {
        return ExcursionEdits.noContent(setCoverImage.execute(
                new SetCoverImageUseCase.Command(id, supplier.supplierId(), mediaId)));
    }

    @DeleteMapping("/images/{mediaId}")
    ResponseEntity<Void> deleteImage(
            @PathVariable UUID id, @PathVariable UUID mediaId, @CurrentSupplier UserRole.SupplierRole supplier) {
        return ExcursionEdits.noContent(removeImage.execute(
                new RemoveImageUseCase.Command(id, supplier.supplierId(), mediaId)));
    }

    @PostMapping(value = "/videos", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    ResponseEntity<Void> uploadVideo(
            @PathVariable UUID id, @RequestPart("file") MultipartFile file,
            @CurrentSupplier UserRole.SupplierRole supplier) {
        return ExcursionEdits.noContent(addVideo.execute(new AddVideoUseCase.Command(id, supplier.supplierId(), file)));
    }

    /**
     * Attach a video whose bytes were uploaded straight to object storage.
     *
     * <p>The counterpart to the multipart upload above. Needed because a video is larger than the request body a
     * managed platform accepts, so that route is unavailable in production — the client uploads via
     * {@code /api/media/uploads} and then attaches the resulting id here.
     */
    @PostMapping("/videos/{mediaId}")
    ResponseEntity<Void> attachVideo(
            @PathVariable UUID id, @PathVariable UUID mediaId,
            @CurrentSupplier UserRole.SupplierRole supplier) {
        return ExcursionEdits.noContent(attachVideo.execute(
                new AttachVideoUseCase.Command(id, supplier.supplierId(), mediaId)));
    }

    @PatchMapping("/videos/{mediaId}/priority")
    ResponseEntity<Void> reorderVideo(
            @PathVariable UUID id, @PathVariable UUID mediaId, @Valid @RequestBody ReorderMediaRequest request,
            @CurrentSupplier UserRole.SupplierRole supplier) {
        return ExcursionEdits.noContent(reorderVideo.execute(
                new ReorderVideoUseCase.Command(id, supplier.supplierId(), mediaId, request.priority())));
    }

    @DeleteMapping("/videos/{mediaId}")
    ResponseEntity<Void> deleteVideo(
            @PathVariable UUID id, @PathVariable UUID mediaId, @CurrentSupplier UserRole.SupplierRole supplier) {
        return ExcursionEdits.noContent(removeVideo.execute(
                new RemoveVideoUseCase.Command(id, supplier.supplierId(), mediaId)));
    }
}
