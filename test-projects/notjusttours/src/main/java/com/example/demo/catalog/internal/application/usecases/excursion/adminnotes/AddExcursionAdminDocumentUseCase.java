package com.example.demo.catalog.internal.application.usecases.excursion.adminnotes;

import com.example.demo.catalog.internal.domain.adminnotes.ExcursionAdminDocument;
import com.example.demo.catalog.internal.domain.adminnotes.ExcursionAdminDocumentRepository;
import com.example.demo.catalog.internal.domain.excursion.ExcursionException;
import com.example.demo.catalog.internal.domain.excursion.ExcursionRepository;
import com.example.demo.security.UserRole;
import com.example.demo.shared.annotations.UseCase;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * Uploads one admin-only document into an excursion's library. Order matters: validate, then the cheap
 * existence check, and only THEN move bytes — refusing before the upload is the only mitigation for orphan
 * blobs on rollback (the media sweeper never garbage-collects completed rows).
 */
@UseCase
public class AddExcursionAdminDocumentUseCase {

    private final ExcursionRepository excursions;
    private final ExcursionAdminDocumentRepository documents;
    private final ExcursionDocumentIngest ingest;

    AddExcursionAdminDocumentUseCase(ExcursionRepository excursions,
            ExcursionAdminDocumentRepository documents, ExcursionDocumentIngest ingest) {
        this.excursions = excursions;
        this.documents = documents;
        this.ingest = ingest;
    }

    @Transactional
    public ExcursionAdminDocument execute(UUID excursionId, UserRole.AdminRole admin, MultipartFile file) {
        ingest.validate(file);
        if (!excursions.existsById(excursionId)) {
            throw new ExcursionException.ExcursionNotFound(excursionId);
        }
        return documents.save(ingest.ingest(excursionId, file, admin));
    }
}
