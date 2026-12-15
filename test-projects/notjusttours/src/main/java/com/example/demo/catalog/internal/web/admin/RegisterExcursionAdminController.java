package com.example.demo.catalog.internal.web.admin;

import com.example.demo.catalog.internal.application.usecases.excursion.register.RegisterExcursionCommand;
import com.example.demo.catalog.internal.application.usecases.excursion.register.RegisterExcursionUseCase;
import com.example.demo.catalog.internal.domain.excursion.ExcursionException;
import com.example.demo.catalog.internal.web.inputs.AdminRegisterExcursionRequest;
import com.example.demo.security.CurrentAdmin;
import com.example.demo.security.UserRole;
import com.example.demo.shared.domain.Result;
import jakarta.validation.Valid;
import java.util.List;
import com.example.demo.shared.web.ApiProblem;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Admin API for registering excursions ({@code /api/admin/excursions}; ROLE_ADMIN). A multipart request: the
 * {@code data} part is the JSON {@link AdminRegisterExcursionRequest} body (validated) — everything a supplier
 * sends plus the target {@code supplierId}, since an admin registers on behalf of any supplier — and the
 * optional {@code coverImage} / {@code galleryImages} / {@code videos} parts are the media files. The owner
 * comes from the body; the acting admin ({@link CurrentAdmin}) is recorded as the creator. The request is
 * mapped to a {@link RegisterExcursionCommand} and handed to the {@link RegisterExcursionUseCase}.
 */
@RestController
@RequestMapping("/api/admin/excursions")
class RegisterExcursionAdminController {

    private final RegisterExcursionUseCase register;

    RegisterExcursionAdminController(RegisterExcursionUseCase register) {
        this.register = register;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    ResponseEntity<RegisteredResponse> register(
            @RequestPart("data") @Valid AdminRegisterExcursionRequest request,
            @RequestPart(value = "coverImage", required = false) MultipartFile coverImage,
            @RequestPart(value = "galleryImages", required = false) List<MultipartFile> galleryImages,
            @RequestPart(value = "videos", required = false) List<MultipartFile> videos,
            @CurrentAdmin UserRole.AdminRole admin) {
        request.setCoverImage(coverImage);
        request.setGalleryImages(galleryImages);
        request.setVideos(videos);

        RegisterExcursionCommand command = request.toCommand(admin.id().toString());
        return switch (register.execute(command)) {
            case Result.Success<String, ExcursionException> success ->
                    ResponseEntity.status(HttpStatus.CREATED).body(new RegisteredResponse(success.value()));
            case Result.Failure<String, ExcursionException> failure -> throw failure.error();
        };
    }

    /**
     * A registration has no 404 arm — nothing is being addressed yet — so a slug clash is the only conflict
     * and everything else is a bad request. That is why this stays here instead of deferring to
     * {@code ExcursionExceptionAdvice}, whose {@code ExcursionNotFound} → 404 would be wrong on this path.
     */
    @ExceptionHandler(ExcursionException.class)
    ResponseEntity<ProblemDetail> onExcursionError(ExcursionException ex) {
        HttpStatus status = ex instanceof ExcursionException.SlugAlreadyExists
                ? HttpStatus.CONFLICT
                : HttpStatus.BAD_REQUEST;
        return ApiProblem.response(status, ex);
    }

    /** Success body: the slug of the newly registered (draft) excursion. */
    record RegisteredResponse(String slug) {
    }
}
