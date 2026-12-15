package com.example.demo.catalog.internal.application.usecases.excursion.adminnotes;

import com.example.demo.catalog.internal.domain.adminnotes.ExcursionAdminNote;
import com.example.demo.catalog.internal.domain.adminnotes.ExcursionAdminNoteRepository;
import com.example.demo.catalog.internal.domain.excursion.ExcursionException;
import com.example.demo.catalog.internal.domain.excursion.ExcursionRepository;
import com.example.demo.security.UserRole;
import com.example.demo.shared.annotations.UseCase;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Appends one admin-only note to an excursion's internal thread. A plain {@code @UseCase} rather than the
 * {@code ExcursionUseCase} base — notes are their own aggregate beside the excursion, which is only
 * existence-checked, never loaded.
 */
@UseCase
public class AddExcursionAdminNoteUseCase {

    /** Longest accepted note, in code points — an emoji-heavy note is two chars per symbol (support's rule). */
    static final int MAX_BODY_LENGTH = 10_000;

    private final ExcursionRepository excursions;
    private final ExcursionAdminNoteRepository notes;

    AddExcursionAdminNoteUseCase(ExcursionRepository excursions, ExcursionAdminNoteRepository notes) {
        this.excursions = excursions;
        this.notes = notes;
    }

    @Transactional
    public ExcursionAdminNote execute(UUID excursionId, UserRole.AdminRole admin, String body) {
        if (body == null || body.isBlank()) {
            throw new ExcursionException.InvalidAdminNote("a note needs a body");
        }
        if (body.codePointCount(0, body.length()) > MAX_BODY_LENGTH) {
            throw new ExcursionException.InvalidAdminNote("the note is too long (max " + MAX_BODY_LENGTH + " characters)");
        }
        if (!excursions.existsById(excursionId)) {
            throw new ExcursionException.ExcursionNotFound(excursionId);
        }
        return notes.save(ExcursionAdminNote.of(
                excursionId, admin.id(), ExcursionDocumentIngest.authorName(admin), body.strip()));
    }
}
