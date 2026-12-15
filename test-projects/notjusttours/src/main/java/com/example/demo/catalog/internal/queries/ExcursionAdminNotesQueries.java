package com.example.demo.catalog.internal.queries;

import com.example.demo.catalog.internal.domain.adminnotes.ExcursionAdminDocumentRepository;
import com.example.demo.catalog.internal.domain.adminnotes.ExcursionAdminNoteRepository;
import com.example.demo.catalog.internal.queries.views.AdminDocumentRow;
import com.example.demo.catalog.internal.queries.views.AdminNoteRow;
import com.example.demo.shared.annotations.Queries;
import java.util.List;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/** Reads for the admin-only excursion notes thread and document library (never any public surface). */
@Queries
public class ExcursionAdminNotesQueries {

    private final ExcursionAdminNoteRepository notes;
    private final ExcursionAdminDocumentRepository documents;

    ExcursionAdminNotesQueries(ExcursionAdminNoteRepository notes, ExcursionAdminDocumentRepository documents) {
        this.notes = notes;
        this.documents = documents;
    }

    /** The excursion's thread, oldest first. */
    @Transactional(readOnly = true)
    public List<AdminNoteRow> notes(UUID excursionId) {
        return notes.findByExcursion(excursionId).stream()
                .map(note -> new AdminNoteRow(note.id(), note.body(), note.authorAdminId(),
                        note.authorName(), note.createdAt()))
                .toList();
    }

    /** The excursion's library, newest first. */
    @Transactional(readOnly = true)
    public List<AdminDocumentRow> documents(UUID excursionId) {
        return documents.findByExcursion(excursionId).stream()
                .map(document -> new AdminDocumentRow(document.id(), document.mediaId(), document.filename(),
                        document.mimeType(), document.sizeBytes(), document.uploaderName(),
                        document.createdAt(), document.isImage()))
                .toList();
    }
}
