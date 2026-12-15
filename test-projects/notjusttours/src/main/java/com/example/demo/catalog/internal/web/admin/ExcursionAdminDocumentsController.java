package com.example.demo.catalog.internal.web.admin;

import com.example.demo.catalog.internal.application.usecases.excursion.adminnotes.AddExcursionAdminDocumentUseCase;
import com.example.demo.catalog.internal.application.usecases.excursion.adminnotes.DeleteExcursionAdminDocumentUseCase;
import com.example.demo.catalog.internal.domain.excursion.ExcursionException;
import com.example.demo.catalog.internal.domain.excursion.ExcursionRepository;
import com.example.demo.catalog.internal.queries.ExcursionAdminNotesQueries;
import com.example.demo.catalog.internal.queries.views.AdminDocumentRow;
import com.example.demo.security.CurrentAdmin;
import com.example.demo.security.UserRole;
import java.util.List;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * The admin-only document library on an excursion ({@code /api/admin/excursions/{excursionId}/documents};
 * ROLE_ADMIN) — the official supplier material (descriptions, price lists) as images, PDFs, Word or Excel
 * files. Bytes are served by {@code GET /api/media/{mediaId}} where PRIVATE access answers admins only.
 * Same structural isolation as the notes thread: no supplier counterpart, nothing on {@code ExcursionView}.
 * One file per POST (the UI loops a multi-select); writes return the refreshed library.
 */
@RestController
@RequestMapping("/api/admin/excursions/{excursionId}/documents")
class ExcursionAdminDocumentsController {

    private final ExcursionAdminNotesQueries queries;
    private final ExcursionRepository excursions;
    private final AddExcursionAdminDocumentUseCase add;
    private final DeleteExcursionAdminDocumentUseCase delete;

    ExcursionAdminDocumentsController(ExcursionAdminNotesQueries queries, ExcursionRepository excursions,
            AddExcursionAdminDocumentUseCase add, DeleteExcursionAdminDocumentUseCase delete) {
        this.queries = queries;
        this.excursions = excursions;
        this.add = add;
        this.delete = delete;
    }

    @GetMapping
    List<AdminDocumentRow> list(@PathVariable UUID excursionId) {
        requireExcursion(excursionId);
        return queries.documents(excursionId);
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    List<AdminDocumentRow> upload(@CurrentAdmin UserRole.AdminRole admin, @PathVariable UUID excursionId,
            @RequestPart("file") MultipartFile file) {
        add.execute(excursionId, admin, file);
        return queries.documents(excursionId);
    }

    @DeleteMapping("/{documentId}")
    List<AdminDocumentRow> delete(@PathVariable UUID excursionId, @PathVariable UUID documentId) {
        delete.execute(excursionId, documentId);
        return queries.documents(excursionId);
    }

    private void requireExcursion(UUID excursionId) {
        if (!excursions.existsById(excursionId)) {
            throw new ExcursionException.ExcursionNotFound(excursionId);
        }
    }
}
