package com.example.demo.iam.internal.application.cleanup;

import com.example.demo.iam.internal.domain.cleanup.CleanupWindow;
import com.example.demo.iam.internal.domain.user.UserState;
import com.example.demo.iam.internal.queries.cleanup.CleanupCandidateRepository;
import com.example.demo.shared.Page;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Read-only eligibility preview; deletion must independently lock and recheck. */
@Service
public class CleanupSearchPreview {

    private final CleanupCandidateRepository candidates;
    private final CleanupProtectionChecks protections;
    private final Clock clock;

    public CleanupSearchPreview(CleanupCandidateRepository candidates,
                                CleanupProtectionChecks protections, Clock clock) {
        this.candidates = candidates;
        this.protections = protections;
        this.clock = clock;
    }

    @Transactional(readOnly = true, timeout = 5)
    public SearchPreview search(int createdWithinHours, int minimumAgeHours,
                                Instant asOf, int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new IllegalArgumentException(
                    "Use a non-negative page and size 1–100.");
        }
        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        Instant anchor = asOf == null ? now : asOf.truncatedTo(ChronoUnit.MICROS);
        if (anchor.isAfter(now) || anchor.isBefore(now.minus(24, ChronoUnit.HOURS))) {
            throw new IllegalArgumentException(
                    "Search timestamp must be within the last 24 hours. Refresh the search.");
        }
        CleanupWindow window = new CleanupWindow(anchor, createdWithinHours, minimumAgeHours);
        var matches = candidates.search(window, page, size);
        Set<UUID> ids = matches.items().stream()
                .map(CleanupCandidateRepository.Candidate::id)
                .collect(Collectors.toSet());
        var reasons = protections.blockingReasons(ids);
        List<AccountPreview> rows = matches.items().stream().map(candidate -> {
            List<String> blocking = reasons.get(candidate.id()).stream().sorted().toList();
            return new AccountPreview(
                    candidate.id(), candidate.email(), candidate.displayName(),
                    candidate.createdAt(),
                    Duration.between(candidate.createdAt(), anchor).getSeconds(),
                    UserState.PENDING_VERIFICATION, blocking.isEmpty(), blocking);
        }).toList();
        return new SearchPreview(
                anchor, createdWithinHours, minimumAgeHours,
                window.createdFrom(), window.createdThrough(),
                new Page<>(rows, matches.page(), matches.size(), matches.total()));
    }

    public record SearchPreview(
            Instant asOf,
            int createdWithinHours,
            int minimumAgeHours,
            Instant createdFrom,
            Instant createdThrough,
            Page<AccountPreview> results) {}

    public record AccountPreview(
            UUID id,
            String email,
            String displayName,
            Instant createdAt,
            long ageSeconds,
            UserState state,
            boolean eligible,
            List<String> blockingReasons) {}
}
