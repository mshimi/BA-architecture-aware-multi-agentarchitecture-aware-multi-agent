package com.example.demo.iam.internal.application.cleanup;

import com.example.demo.iam.internal.domain.cleanup.CleanupWindow;
import com.example.demo.iam.internal.infrastructure.cleanup.CleanupSelectionRepository;
import com.example.demo.iam.internal.queries.cleanup.CleanupCandidateRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PrepareCleanupSelection {

    private final CleanupCandidateRepository candidates;
    private final CleanupProtectionChecks protections;
    private final CleanupSelectionRepository selections;
    private final Clock clock;

    public PrepareCleanupSelection(CleanupCandidateRepository candidates,
                                   CleanupProtectionChecks protections,
                                   CleanupSelectionRepository selections, Clock clock) {
        this.candidates = candidates;
        this.protections = protections;
        this.selections = selections;
        this.clock = clock;
    }

    @Transactional(isolation = Isolation.REPEATABLE_READ, timeout = 15)
    public PreparedSelection prepare(UUID actorId, Request request) {
        Objects.requireNonNull(actorId, "actorId");
        Objects.requireNonNull(request, "request");
        Instant preparedAt = clock.instant().truncatedTo(ChronoUnit.MICROS);
        CleanupWindow window = new CleanupWindow(
                request.asOf(), request.createdWithinHours(), request.minimumAgeHours());
        if (window.asOf().isAfter(preparedAt)
                || window.asOf().isBefore(preparedAt.minus(24, ChronoUnit.HOURS))) {
            throw new IllegalArgumentException(
                    "Search timestamp must be within the last 24 hours. Refresh the search.");
        }

        UUID selectionId = UUID.randomUUID();
        UUID cursor = null;
        long selectedCount = 0;
        long skippedCount = 0;
        boolean explicit = request.mode() == Mode.SELECTED;
        while (true) {
            var batch = explicit
                    ? candidates.matching(window, request.selectedIds())
                    : candidates.scan(window, cursor, 1000);
            if (explicit && batch.size() != request.selectedIds().size()) {
                throw new IllegalArgumentException(
                        "Some selected accounts no longer match. Refresh the search.");
            }
            if (batch.isEmpty()) break;
            cursor = batch.getLast().id();
            Set<UUID> ids = batch.stream()
                    .map(CleanupCandidateRepository.Candidate::id)
                    .filter(id -> !request.excludedIds().contains(id))
                    .collect(Collectors.toSet());
            var reasons = protections.blockingReasons(ids);
            List<UUID> eligible = ids.stream()
                    .filter(id -> reasons.get(id).isEmpty())
                    .sorted().toList();
            if (!eligible.isEmpty()) {
                if (selectedCount == 0) {
                    selections.create(selectionId, actorId, window, preparedAt, eligible);
                } else {
                    selections.append(selectionId, actorId, eligible);
                }
                selectedCount += eligible.size();
            }
            skippedCount += ids.size() - eligible.size();
            if (explicit || batch.size() < 1000) break;
        }
        if (selectedCount == 0) {
            throw new IllegalArgumentException("No eligible accounts remain in this selection.");
        }
        return new PreparedSelection(selectionId, selectedCount, skippedCount,
                preparedAt, preparedAt.plus(24, ChronoUnit.HOURS));
    }

    public enum Mode {
        SELECTED, ALL_MATCHING
    }

    public record Request(
            Instant asOf,
            int createdWithinHours,
            int minimumAgeHours,
            Mode mode,
            Set<UUID> selectedIds,
            Set<UUID> excludedIds) {

        public Request {
            if (asOf == null || mode == null) {
                throw new IllegalArgumentException("Search timestamp and selection mode are required.");
            }
            selectedIds = copyIds(selectedIds);
            excludedIds = copyIds(excludedIds);
            if (mode == Mode.SELECTED && (selectedIds.isEmpty() || !excludedIds.isEmpty())) {
                throw new IllegalArgumentException(
                        "Explicit selection requires account IDs and no exclusions.");
            }
            if (mode == Mode.ALL_MATCHING && !selectedIds.isEmpty()) {
                throw new IllegalArgumentException(
                        "All-matching selection accepts exclusions, not explicit account IDs.");
            }
        }

        private static Set<UUID> copyIds(Set<UUID> ids) {
            if (ids == null) return Set.of();
            if (ids.size() > 1000 || ids.stream().anyMatch(Objects::isNull)) {
                throw new IllegalArgumentException(
                        "Supply at most 1000 non-null IDs in each selection list.");
            }
            return Set.copyOf(ids);
        }
    }

    public record PreparedSelection(
            UUID id,
            long selectedCount,
            long skippedCount,
            Instant preparedAt,
            Instant expiresAt) {}
}
