package com.example.demo.iam.internal.application.cleanup;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.example.demo.iam.internal.domain.cleanup.CleanupWindow;
import com.example.demo.iam.internal.queries.cleanup.CleanupCandidateRepository;
import com.example.demo.shared.Page;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class CleanupSearchPreviewTest {

    private static final Instant NOW = Instant.parse("2026-09-16T12:00:00Z");
    private final CleanupCandidateRepository candidates = mock(CleanupCandidateRepository.class);
    private final CleanupProtectionChecks protections = mock(CleanupProtectionChecks.class);
    private final CleanupSearchPreview preview = new CleanupSearchPreview(
            candidates, protections, Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void usesServerTimeAndIncludesSortedProtectionReasons() {
        UUID id = seedCandidate();
        when(protections.blockingReasons(Set.of(id))).thenReturn(
                Map.of(id, Set.of("ORDER_HISTORY", "CREDIT_HISTORY")));

        var result = preview.search(168, 24, null, 0, 20);
        assertThat(result.asOf()).isEqualTo(NOW);
        assertThat(result.createdFrom()).isEqualTo(NOW.minusSeconds(168 * 3600L));
        assertThat(result.createdThrough()).isEqualTo(NOW.minusSeconds(24 * 3600L));
        assertThat(result.results().items()).hasSize(1);
        var row = result.results().items().getFirst();
        assertThat(row.eligible()).isFalse();
        assertThat(row.ageSeconds()).isEqualTo(48 * 3600L);
        assertThat(row.blockingReasons()).containsExactly("CREDIT_HISTORY", "ORDER_HISTORY");
        verify(candidates).search(new CleanupWindow(NOW, 168, 24), 0, 20);
    }

    @Test
    void doesNotReturnAPreviewWhenProtectionChecksFail() {
        UUID id = seedCandidate();
        var failure = new IllegalStateException("Protection lookup unavailable");
        when(protections.blockingReasons(Set.of(id))).thenThrow(failure);
        assertThatThrownBy(() -> preview.search(168, 24, null, 0, 20))
                .isSameAs(failure);
    }

    @ParameterizedTest
    @ValueSource(longs = {1, -86401})
    void rejectsFutureAndExpiredSearchTimestamps(long offsetSeconds) {
        assertThatThrownBy(() -> preview.search(
                168, 24, NOW.plusSeconds(offsetSeconds), 0, 20))
                .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(candidates, protections);
    }

    private UUID seedCandidate() {
        UUID id = UUID.randomUUID();
        var candidate = new CleanupCandidateRepository.Candidate(
                id, "cleanup@example.invalid", "Cleanup test", NOW.minusSeconds(48 * 3600L));
        when(candidates.search(any(CleanupWindow.class), eq(0), eq(20)))
                .thenReturn(new Page<>(List.of(candidate), 0, 20, 1));
        return id;
    }
}
