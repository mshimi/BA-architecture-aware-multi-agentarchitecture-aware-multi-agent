package com.example.demo.iam.internal.application.cleanup;

import com.example.demo.iam.internal.infrastructure.cleanup.CleanupSelectionRepository;
import com.example.demo.iam.internal.infrastructure.cleanup.CleanupSelectionRepository.Progress;
import com.example.demo.iam.internal.infrastructure.cleanup.CleanupSelectionRepository.Selection;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** Short transactions separate from account deletion, including failure recording after rollback. */
@Service
@Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 5)
public class CleanupBatchState {

    private final CleanupSelectionRepository selections;
    private final Clock clock;

    public CleanupBatchState(CleanupSelectionRepository selections, Clock clock) {
        this.selections = selections;
        this.clock = clock;
    }

    public List<UUID> pending(UUID actorId, UUID selectionId, int limit) {
        Selection selection = confirmedSelection(actorId, selectionId);
        if (!now().isBefore(selection.expiresAt())) {
            throw new ResponseStatusException(HttpStatus.GONE, "Cleanup selection expired. Prepare a new selection.");
        }
        return selections.pendingIds(selectionId, limit);
    }

    public void recordFailure(UUID actorId, UUID selectionId, UUID accountId) {
        confirmedSelection(actorId, selectionId);
        // An attempted deletion may have failed at the expiry boundary. Keep that outcome even then.
        selections.markFailedIfPending(selectionId, accountId, now());
    }

    public Snapshot snapshot(UUID actorId, UUID selectionId) {
        confirmedSelection(actorId, selectionId);
        Instant now = now();
        selections.completeIfFinished(selectionId, now);
        Selection selection = selections.find(selectionId, actorId, false).orElseThrow();
        return new Snapshot(selection.status(), selections.progress(selectionId),
                !now.isBefore(selection.expiresAt()));
    }

    private Selection confirmedSelection(UUID actorId, UUID selectionId) {
        Selection selection = selections.find(selectionId, actorId, true)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Cleanup selection not found."));
        if ("PREPARED".equals(selection.status())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Confirm the cleanup selection first.");
        }
        return selection;
    }

    private Instant now() { return clock.instant().truncatedTo(ChronoUnit.MICROS); }

    public record Snapshot(String status, Progress progress, boolean expired) {}
}
