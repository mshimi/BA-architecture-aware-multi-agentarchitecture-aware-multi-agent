package com.example.demo.catalog.internal.application.usecases.excursion.adminnotes;

import com.example.demo.catalog.internal.domain.adminnotes.ExcursionAdminDocument;
import com.example.demo.catalog.internal.domain.adminnotes.ExcursionAdminDocumentRepository;
import com.example.demo.catalog.internal.domain.excursion.ExcursionException;
import com.example.demo.media.MediaEvent;
import com.example.demo.shared.annotations.UseCase;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.annotation.Transactional;

/**
 * Deletes one admin document — by ANY admin (no uploader check, per the owner's decision) — and asks the
 * media module to drop the bytes. The {@code DeleteRequested} listener runs after commit, so the blob goes
 * only if the row delete actually lands (the {@code excursionref} cover-image pattern).
 */
@UseCase
public class DeleteExcursionAdminDocumentUseCase {

    private final ExcursionAdminDocumentRepository documents;
    private final ApplicationEventPublisher events;

    DeleteExcursionAdminDocumentUseCase(ExcursionAdminDocumentRepository documents,
            ApplicationEventPublisher events) {
        this.documents = documents;
        this.events = events;
    }

    @Transactional
    public void execute(UUID excursionId, UUID documentId) {
        ExcursionAdminDocument document = documents.findById(documentId)
                .filter(found -> found.excursionId().equals(excursionId))
                .orElseThrow(() -> new ExcursionException.AdminDocumentNotFound(documentId));
        documents.delete(document);
        events.publishEvent(new MediaEvent.DeleteRequested.ById(document.mediaId().toString()));
    }
}
