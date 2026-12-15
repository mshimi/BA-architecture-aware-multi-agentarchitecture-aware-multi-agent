package com.example.demo.iam.internal.application.cleanup;

import com.example.demo.iam.internal.infrastructure.cleanup.CleanupSelectionRepository.Progress;
import java.time.Duration;
import java.util.Objects;
import java.util.UUID;
import java.util.function.LongSupplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** Request-driven work only: no scheduler, background executor, or transaction spanning the batch. */
@Service
public class ProcessCleanupBatch {

    private static final Logger log = LoggerFactory.getLogger(ProcessCleanupBatch.class);
    private static final long WORK_BUDGET_NANOS = Duration.ofSeconds(10).toNanos();
    private final CleanupBatchState state;
    private final DeleteSelectedCleanupAccount deletion;
    private final LongSupplier nanoTime;

    @Autowired
    public ProcessCleanupBatch(CleanupBatchState state, DeleteSelectedCleanupAccount deletion) {
        this(state, deletion, System::nanoTime);
    }

    ProcessCleanupBatch(CleanupBatchState state, DeleteSelectedCleanupAccount deletion, LongSupplier nanoTime) {
        this.state = state;
        this.deletion = deletion;
        this.nanoTime = nanoTime;
    }

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public BatchResult process(UUID actorId, UUID selectionId, int limit) {
        Objects.requireNonNull(actorId, "actorId");
        Objects.requireNonNull(selectionId, "selectionId");
        if (limit < 1 || limit > 100) {
            throw new IllegalArgumentException("Process between 1 and 100 accounts per request.");
        }
        long started = nanoTime.getAsLong();
        var pending = state.pending(actorId, selectionId, limit);
        int attempted = 0;
        for (UUID accountId : pending) {
            // Finish any transaction already started; the budget prevents starting another account.
            if (Thread.currentThread().isInterrupted()
                    || nanoTime.getAsLong() - started >= WORK_BUDGET_NANOS) break;
            attempted++;
            try {
                deletion.delete(actorId, selectionId, accountId);
            } catch (ResponseStatusException rejected) {
                if (rejected.getStatusCode().equals(HttpStatus.GONE)) break;
                throw rejected;
            } catch (RuntimeException failed) {
                // The proxied deletion transaction has finished rolling back before this new transaction.
                // Never persist exception messages, SQL, emails or credential data in the item result.
                state.recordFailure(actorId, selectionId, accountId);
                log.warn("Cleanup deletion failed: selectionId={}, accountId={}, failureType={}",
                        selectionId, accountId, failed.getClass().getSimpleName());
            }
        }
        var snapshot = state.snapshot(actorId, selectionId);
        return new BatchResult(selectionId, snapshot.status(), snapshot.progress(), attempted, snapshot.expired());
    }

    public record BatchResult(UUID selectionId, String status, Progress progress, int attempted, boolean expired) {}
}
