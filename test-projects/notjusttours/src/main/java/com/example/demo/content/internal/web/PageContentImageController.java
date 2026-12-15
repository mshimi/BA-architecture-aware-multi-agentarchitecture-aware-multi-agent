package com.example.demo.content.internal.web;

import com.example.demo.content.internal.application.RemovePageImageUseCase;
import com.example.demo.content.internal.application.UploadPageImageUseCase;
import com.example.demo.security.CurrentAdmin;
import com.example.demo.security.UserRole;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Admin image endpoints for page content ({@code /api/admin/pages/{pageKey}/images}, ROLE_ADMIN). One flexible pair of
 * endpoints for <strong>any</strong> image in <strong>any</strong> page: the admin uploads a <em>file</em> (never a
 * media id) addressed to a slot by {@code sectionKey} + a slash {@code path} — e.g. {@code sectionKey=hero&path=background}
 * or {@code sectionKey=services&path=cards/0/background}. The file is stored via the media module and its id is written
 * into that slot of the page. Unknown page → {@code 404}; an unknown section / path → {@code 400}.
 */
@RestController
@RequestMapping("/api/admin/pages/{pageKey}/images")
class PageContentImageController {

    private final UploadPageImageUseCase uploadImage;
    private final RemovePageImageUseCase removeImage;

    PageContentImageController(UploadPageImageUseCase uploadImage, RemovePageImageUseCase removeImage) {
        this.uploadImage = uploadImage;
        this.removeImage = removeImage;
    }

    /** Upload a file into the addressed image slot; returns the stored media id. */
    @PostMapping
    UploadedImage add(@CurrentAdmin UserRole.AdminRole admin, @PathVariable String pageKey,
            @RequestParam String sectionKey, @RequestParam String path, @RequestParam("file") MultipartFile file) {
        return new UploadedImage(uploadImage.upload(pageKey, sectionKey, path, file, admin.id()));
    }

    /** Empty the addressed image slot and delete the underlying media. */
    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void remove(@CurrentAdmin UserRole.AdminRole admin, @PathVariable String pageKey,
            @RequestParam String sectionKey, @RequestParam String path) {
        removeImage.remove(pageKey, sectionKey, path, admin.id());
    }

    record UploadedImage(UUID mediaId) {
    }
}
