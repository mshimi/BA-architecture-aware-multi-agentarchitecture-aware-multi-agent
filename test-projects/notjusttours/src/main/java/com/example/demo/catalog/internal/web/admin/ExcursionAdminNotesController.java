package com.example.demo.catalog.internal.web.admin;

import com.example.demo.catalog.internal.application.usecases.excursion.adminnotes.AddExcursionAdminNoteUseCase;
import com.example.demo.catalog.internal.application.usecases.excursion.adminnotes.DeleteExcursionAdminNoteUseCase;
import com.example.demo.catalog.internal.domain.excursion.ExcursionException;
import com.example.demo.catalog.internal.domain.excursion.ExcursionRepository;
import com.example.demo.catalog.internal.queries.ExcursionAdminNotesQueries;
import com.example.demo.catalog.internal.queries.views.AdminNoteRow;
import com.example.demo.security.CurrentAdmin;
import com.example.demo.security.UserRole;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The admin-only notes thread on an excursion ({@code /api/admin/excursions/{excursionId}/notes};
 * ROLE_ADMIN via the global admin rule). Like the log endpoints, this is a sub-resource that exists ONLY
 * here: no supplier counterpart, and nothing of it on {@code ExcursionView} — so a supplier or customer
 * seeing a note is structurally impossible, not a mapper discipline. Every write returns the refreshed
 * thread (support's idiom), so the UI can swap its cache without a second round trip.
 */
@RestController
@RequestMapping("/api/admin/excursions/{excursionId}/notes")
class ExcursionAdminNotesController {

    private final ExcursionAdminNotesQueries queries;
    private final ExcursionRepository excursions;
    private final AddExcursionAdminNoteUseCase add;
    private final DeleteExcursionAdminNoteUseCase delete;

    ExcursionAdminNotesController(ExcursionAdminNotesQueries queries, ExcursionRepository excursions,
            AddExcursionAdminNoteUseCase add, DeleteExcursionAdminNoteUseCase delete) {
        this.queries = queries;
        this.excursions = excursions;
        this.add = add;
        this.delete = delete;
    }

    @GetMapping
    List<AdminNoteRow> list(@PathVariable UUID excursionId) {
        requireExcursion(excursionId);
        return queries.notes(excursionId);
    }

    @PostMapping
    List<AdminNoteRow> add(@CurrentAdmin UserRole.AdminRole admin, @PathVariable UUID excursionId,
            @RequestBody AddNoteRequest request) {
        add.execute(excursionId, admin, request.body());
        return queries.notes(excursionId);
    }

    @DeleteMapping("/{noteId}")
    List<AdminNoteRow> delete(@PathVariable UUID excursionId, @PathVariable UUID noteId) {
        delete.execute(excursionId, noteId);
        return queries.notes(excursionId);
    }

    private void requireExcursion(UUID excursionId) {
        if (!excursions.existsById(excursionId)) {
            throw new ExcursionException.ExcursionNotFound(excursionId);
        }
    }

    record AddNoteRequest(String body) {
    }
}
