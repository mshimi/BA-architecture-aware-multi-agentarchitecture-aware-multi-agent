package com.example.demo.iam.internal.application.cleanup;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

import com.example.demo.iam.internal.infrastructure.cleanup.CleanupSelectionRepository.Progress;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class ProcessCleanupBatchTest {

    private final UUID actor = UUID.randomUUID();
    private final UUID selection = UUID.randomUUID();
    private final UUID first = UUID.randomUUID();
    private final UUID second = UUID.randomUUID();
    private final CleanupBatchState state = mock(CleanupBatchState.class);
    private final DeleteSelectedCleanupAccount deletion = mock(DeleteSelectedCleanupAccount.class);
    private final AtomicLong nanos = new AtomicLong();
    private final ProcessCleanupBatch batches = new ProcessCleanupBatch(state, deletion, nanos::get);

    @ParameterizedTest
    @ValueSource(ints = {-1, 0, 101, Integer.MAX_VALUE})
    void rejectsInvalidLimitsBeforeLoadingAnySelection(int limit) {
        assertThatThrownBy(() -> batches.process(actor, selection, limit))
                .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(state, deletion);
    }

    @Test
    void stopsAtTheExactBudgetBoundaryWithoutStartingAnotherAccount() {
        pending();
        when(deletion.delete(actor, selection, first)).thenAnswer(call -> {
            nanos.set(Duration.ofSeconds(10).toNanos());
            return null;
        });

        assertThat(batches.process(actor, selection, 2).attempted()).isEqualTo(1);
        verify(deletion, never()).delete(actor, selection, second);
        verify(state).snapshot(actor, selection);
    }

    @Test
    void timeSpentLoadingTheSelectionCountsAgainstTheBudget() {
        pending();
        when(state.pending(actor, selection, 2)).thenAnswer(call -> {
            nanos.set(Duration.ofSeconds(10).toNanos());
            return List.of(first, second);
        });
        assertThat(batches.process(actor, selection, 2).attempted()).isZero();
        verifyNoInteractions(deletion);
    }

    @Test
    void expiryDuringDeletionStopsTheBatchWithoutMislabelingTheAccountAsFailed() {
        pending();
        when(deletion.delete(actor, selection, first)).thenThrow(new ResponseStatusException(HttpStatus.GONE));
        when(state.snapshot(actor, selection)).thenReturn(new CleanupBatchState.Snapshot(
                "RUNNING", new Progress(2, 0, 0, 0), true));

        assertThat(batches.process(actor, selection, 2).expired()).isTrue();
        verify(deletion, never()).delete(actor, selection, second);
        verify(state, never()).recordFailure(any(), any(), any());
    }

    @Test
    void recordsARolledBackFailureBeforeContinuingWithTheNextAccount() {
        pending();
        when(deletion.delete(actor, selection, first)).thenThrow(new IllegalStateException("Test failure"));
        assertThat(batches.process(actor, selection, 2).attempted()).isEqualTo(2);
        var order = inOrder(deletion, state);
        order.verify(deletion).delete(actor, selection, first);
        order.verify(state).recordFailure(actor, selection, first);
        order.verify(deletion).delete(actor, selection, second);
        order.verify(state).snapshot(actor, selection);
    }

    @Test
    void failureRecordingErrorsStopTheRequestAndLeaveRecoveryToALaterRequest() {
        pending();
        when(deletion.delete(actor, selection, first)).thenThrow(new IllegalStateException("Delete failed"));
        var unavailable = new IllegalStateException("Database unavailable");
        doThrow(unavailable).when(state).recordFailure(actor, selection, first);

        assertThatThrownBy(() -> batches.process(actor, selection, 2)).isSameAs(unavailable);
        verify(deletion, never()).delete(actor, selection, second);
        verify(state, never()).snapshot(any(), any());
    }

    @Test
    void ownershipOrSelectionErrorsAreNotConvertedToAccountFailures() {
        pending();
        var missing = new ResponseStatusException(HttpStatus.NOT_FOUND);
        when(deletion.delete(actor, selection, first)).thenThrow(missing);
        assertThatThrownBy(() -> batches.process(actor, selection, 2)).isSameAs(missing);
        verify(state, never()).recordFailure(any(), any(), any());
        verify(deletion, never()).delete(actor, selection, second);
    }

    private void pending() {
        when(state.pending(actor, selection, 2)).thenReturn(List.of(first, second));
        when(state.snapshot(actor, selection)).thenReturn(new CleanupBatchState.Snapshot(
                "RUNNING", new Progress(1, 1, 0, 0), false));
    }
}
