package com.example.demo.iam.internal.application.cleanup;

import com.example.demo.iam.CleanupAccountDeletionAudit;
import com.example.demo.iam.CleanupAccountDeletionAudit.Deletion;
import com.example.demo.iam.internal.infrastructure.cleanup.CleanupAccountRepository;
import com.example.demo.iam.internal.infrastructure.cleanup.CleanupAccountRepository.Outcome;
import com.example.demo.iam.internal.infrastructure.cleanup.CleanupSelectionRepository;
import com.example.demo.iam.internal.infrastructure.cleanup.CleanupSelectionRepository.Selection;
import com.example.demo.iam.internal.queries.cleanup.CleanupCandidateRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.springframework.context.annotation.Lazy;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** One account per transaction; exceptions leave the item pending for the batch coordinator. */
@Service
public class DeleteSelectedCleanupAccount {

    private final CleanupSelectionRepository selections;
    private final CleanupAccountRepository accounts;
    private final CleanupCandidateRepository candidates;
    private final CleanupProtectionChecks protections;
    private final CleanupAccountDeletionAudit audit;
    private final Clock clock;

    public DeleteSelectedCleanupAccount(CleanupSelectionRepository selections,
            CleanupAccountRepository accounts, CleanupCandidateRepository candidates,
            CleanupProtectionChecks protections, @Lazy CleanupAccountDeletionAudit audit, Clock clock) {
        this.selections = selections;
        this.accounts = accounts;
        this.candidates = candidates;
        this.protections = protections;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 5)
    public Outcome delete(UUID actorId, UUID selectionId, UUID accountId) {
        Objects.requireNonNull(actorId, "actorId");
        Objects.requireNonNull(selectionId, "selectionId");
        Objects.requireNonNull(accountId, "accountId");
        Selection selection = selections.find(selectionId, actorId, true)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Cleanup selection not found."));
        requireUnexpired(selection);
        if ("PREPARED".equals(selection.status())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Confirm the cleanup selection first.");
        }
        Outcome item = accounts.lockItem(selectionId, accountId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Cleanup item not found."));
        if (!"PENDING".equals(item.status())) return item;
        if (!"RUNNING".equals(selection.status())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Cleanup selection is not running.");
        }

        String reason = null;
        if (!accounts.lockAccount(accountId)) {
            reason = "ACCOUNT_MISSING";
        } else if (candidates.matching(selection.window(), Set.of(accountId)).isEmpty()) {
            reason = "ACCOUNT_NO_LONGER_ELIGIBLE";
        } else {
            reason = protections.blockingReasons(Set.of(accountId)).get(accountId)
                    .stream().sorted().findFirst().orElse(null);
        }
        // Time spent waiting for locks or checking other modules must not extend the selection's lifetime.
        Instant now = requireUnexpired(selection);
        if (reason != null) {
            return accounts.finish(selectionId, accountId, "SKIPPED", reason, now);
        }
        protections.deleteSignupData(accountId);
        accounts.deleteAccount(accountId);
        audit.deleted(new Deletion(selectionId, actorId, accountId, now));
        return accounts.finish(selectionId, accountId, "DELETED", null, now);
    }

    private Instant requireUnexpired(Selection selection) {
        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        if (!now.isBefore(selection.expiresAt())) {
            throw new ResponseStatusException(HttpStatus.GONE, "Cleanup selection expired. Prepare a new selection.");
        }
        return now;
    }
}
