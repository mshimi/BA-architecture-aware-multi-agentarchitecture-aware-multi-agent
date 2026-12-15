package com.example.demo.catalog.internal.application.usecases.excursion.adminnotes;

import com.example.demo.catalog.internal.domain.adminnotes.ExcursionAdminNote;
import com.example.demo.catalog.internal.domain.adminnotes.ExcursionAdminNoteRepository;
import com.example.demo.catalog.internal.domain.excursion.ExcursionException;
import com.example.demo.shared.annotations.UseCase;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Deletes one admin note — by ANY admin, deliberately (all admins are equally trusted here; there is no
 * author check, per the owner's decision). The excursion-match guard keeps a note id from being deleted
 * through a different excursion's URL.
 */
@UseCase
public class DeleteExcursionAdminNoteUseCase {

    private final ExcursionAdminNoteRepository notes;

    DeleteExcursionAdminNoteUseCase(ExcursionAdminNoteRepository notes) {
        this.notes = notes;
    }

    @Transactional
    public void execute(UUID excursionId, UUID noteId) {
        ExcursionAdminNote note = notes.findById(noteId)
                .filter(found -> found.excursionId().equals(excursionId))
                .orElseThrow(() -> new ExcursionException.AdminNoteNotFound(noteId));
        notes.delete(note);
    }
}
