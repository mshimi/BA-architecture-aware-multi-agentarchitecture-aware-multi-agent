package com.example.demo.iam.internal.application.cleanup;

import com.example.demo.iam.CleanupSelectionAudit;
import com.example.demo.iam.CleanupSelectionAudit.Confirmation;
import com.example.demo.iam.internal.infrastructure.cleanup.CleanupSelectionRepository;
import com.example.demo.iam.internal.infrastructure.cleanup.CleanupSelectionRepository.Item;
import com.example.demo.iam.internal.infrastructure.cleanup.CleanupSelectionRepository.Progress;
import com.example.demo.iam.internal.infrastructure.cleanup.CleanupSelectionRepository.Selection;
import com.example.demo.shared.Page;
import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.springframework.context.annotation.Lazy;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class CleanupSelectionLifecycle {

    private final CleanupSelectionRepository selections;
    private final CleanupSelectionAudit audit;
    private final Clock clock;

    public CleanupSelectionLifecycle(CleanupSelectionRepository selections,
                                     @Lazy CleanupSelectionAudit audit, Clock clock) {
        this.selections = selections;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ, timeout = 5)
    public Review review(UUID actorId, UUID selectionId, int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new IllegalArgumentException("Use a non-negative page and size 1–100.");
        }
        Selection selection = find(actorId, selectionId, false);
        return new Review(selection,
                !clock.instant().isBefore(selection.expiresAt()),
                selections.progress(selectionId),
                selections.items(selection, page, size));
    }

    @Transactional(timeout = 5)
    public Selection confirm(UUID actorId, UUID selectionId, String confirmation) {
        if (!"DELETE".equals(confirmation)) {
            throw new IllegalArgumentException("Type DELETE to confirm this selection.");
        }
        Selection selection = find(actorId, selectionId, true);
        var now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        if (!now.isBefore(selection.expiresAt())) {
            throw new ResponseStatusException(HttpStatus.GONE,
                    "Cleanup selection expired. Prepare a new selection.");
        }
        if (!"PREPARED".equals(selection.status())) {
            return selection;
        }
        selections.markConfirmed(selectionId, actorId, now);
        var window = selection.window();
        audit.confirmed(new Confirmation(selectionId, actorId,
                selection.selectedCount(), window.asOf(),
                window.createdWithinHours(), window.minimumAgeHours(), now));
        return find(actorId, selectionId, false);
    }

    private Selection find(UUID actorId, UUID selectionId, boolean lock) {
        return selections.find(selectionId, actorId, lock)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Cleanup selection not found."));
    }

    public record Review(
            Selection selection,
            boolean expired,
            Progress progress,
            Page<Item> items) {}
}
