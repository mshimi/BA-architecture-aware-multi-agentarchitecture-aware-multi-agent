package com.example.demo.catalog.internal.application.listeners.logs;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.demo.catalog.ExcursionEvent;
import com.example.demo.catalog.internal.domain.excursion.cancellation.CancellationPolicy;
import com.example.demo.catalog.internal.domain.excursion.cancellation.CancellationTier;
import com.example.demo.catalog.internal.domain.logs.cancellations.CancellationPolicyLogEntry;
import com.example.demo.catalog.internal.domain.logs.cancellations.CancellationPolicyLogEntryRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/**
 * Unit test for {@link CancellationPolicyLogListener}: an assign records one active entry (idempotent on
 * redelivery), an unassign deactivates the matching entry.
 */
class CancellationPolicyLogListenerTest {

    private final CancellationPolicyLogEntryRepository log = mock(CancellationPolicyLogEntryRepository.class);
    private final CancellationPolicyLogListener listener = new CancellationPolicyLogListener(log);

    private final UUID excursionId = UUID.randomUUID();
    private final CancellationPolicy policy = CancellationPolicy.create(
            "Standard", "48h notice", List.of(new CancellationTier(48, 100, 0), new CancellationTier(24, 50, 0)));

    @Test
    void assignRecordsAnActiveEntry() {
        when(log.findById(policy.id())).thenReturn(Optional.empty());

        listener.on(new ExcursionEvent.CancellationPolicyAssigned(excursionId, policy));

        ArgumentCaptor<CancellationPolicyLogEntry> saved = ArgumentCaptor.forClass(CancellationPolicyLogEntry.class);
        verify(log).save(saved.capture());
        CancellationPolicyLogEntry entry = saved.getValue();
        assertThat(entry.id()).isEqualTo(policy.id());
        assertThat(entry.excursionId()).isEqualTo(excursionId);
        assertThat(entry.name()).isEqualTo("Standard");
        assertThat(entry.notes()).isEqualTo("48h notice");
        assertThat(entry.tiers()).hasSize(2);
        assertThat(entry.state()).isEqualTo(CancellationPolicyLogEntry.State.ACTIVE);
    }

    @Test
    void assignIgnoresRedelivery() {
        when(log.findById(policy.id()))
                .thenReturn(Optional.of(CancellationPolicyLogEntry.activeFrom(excursionId, policy)));

        listener.on(new ExcursionEvent.CancellationPolicyAssigned(excursionId, policy));

        verify(log, never()).save(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void unassignDeactivatesTheEntry() {
        CancellationPolicyLogEntry active = CancellationPolicyLogEntry.activeFrom(excursionId, policy);
        when(log.findById(policy.id())).thenReturn(Optional.of(active));

        listener.on(new ExcursionEvent.CancellationPolicyUnassigned(excursionId, policy.id()));

        assertThat(active.state()).isEqualTo(CancellationPolicyLogEntry.State.INACTIVE);
        verify(log).save(active);
    }

    @Test
    void unassignIgnoresAnUnknownPolicy() {
        when(log.findById(policy.id())).thenReturn(Optional.empty());

        listener.on(new ExcursionEvent.CancellationPolicyUnassigned(excursionId, policy.id()));

        verify(log, never()).save(org.mockito.ArgumentMatchers.any());
    }
}
