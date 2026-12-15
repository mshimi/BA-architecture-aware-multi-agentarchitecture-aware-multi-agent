package com.example.demo.catalog.internal.application.listeners.logs;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.demo.catalog.ExcursionEvent;
import com.example.demo.catalog.internal.domain.excursion.children.ChildAgeBand;
import com.example.demo.catalog.internal.domain.excursion.children.ChildrenPolicy;
import com.example.demo.catalog.internal.domain.excursion.children.ChildrenPolicyUsage;
import com.example.demo.catalog.internal.domain.logs.childrenpolicies.ChildrenPolicyLogEntry;
import com.example.demo.catalog.internal.domain.logs.childrenpolicies.ChildrenPolicyLogEntryRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/**
 * Unit test for {@link ChildrenPolicyLogListener} — mirrors the (untested) AreaTransfer listener's contract:
 * an assign records one active entry (idempotent on redelivery), an unassign deactivates the matching entry.
 */
class ChildrenPolicyLogListenerTest {

    private final ChildrenPolicyLogEntryRepository log = mock(ChildrenPolicyLogEntryRepository.class);
    private final ChildrenPolicyLogListener listener = new ChildrenPolicyLogListener(log);

    private final UUID excursionId = UUID.randomUUID();
    private final ChildrenPolicy policy = ChildrenPolicy.create(
            "Kids", ChildrenPolicyUsage.EXCURSION, List.of(new ChildAgeBand("child", 2, 11, 50, 0)));

    @Test
    void assignRecordsAnActiveEntry() {
        when(log.findById(policy.id())).thenReturn(Optional.empty());

        listener.on(new ExcursionEvent.ChildrenPolicyAssigned(excursionId, policy));

        ArgumentCaptor<ChildrenPolicyLogEntry> saved = ArgumentCaptor.forClass(ChildrenPolicyLogEntry.class);
        verify(log).save(saved.capture());
        ChildrenPolicyLogEntry entry = saved.getValue();
        assertThat(entry.id()).isEqualTo(policy.id());
        assertThat(entry.excursionId()).isEqualTo(excursionId);
        assertThat(entry.name()).isEqualTo("Kids");
        assertThat(entry.usage()).isEqualTo(ChildrenPolicyUsage.EXCURSION);
        assertThat(entry.bands()).hasSize(1);
        assertThat(entry.state()).isEqualTo(ChildrenPolicyLogEntry.State.ACTIVE);
    }

    @Test
    void assignIgnoresRedelivery() {
        when(log.findById(policy.id())).thenReturn(Optional.of(ChildrenPolicyLogEntry.activeFrom(excursionId, policy)));

        listener.on(new ExcursionEvent.ChildrenPolicyAssigned(excursionId, policy));

        verify(log, never()).save(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void unassignDeactivatesTheEntry() {
        ChildrenPolicyLogEntry active = ChildrenPolicyLogEntry.activeFrom(excursionId, policy);
        when(log.findById(policy.id())).thenReturn(Optional.of(active));

        listener.on(new ExcursionEvent.ChildrenPolicyUnassigned(excursionId, policy.id()));

        assertThat(active.state()).isEqualTo(ChildrenPolicyLogEntry.State.INACTIVE);
        verify(log).save(active);
    }

    @Test
    void unassignIgnoresAnUnknownPolicy() {
        when(log.findById(policy.id())).thenReturn(Optional.empty());

        listener.on(new ExcursionEvent.ChildrenPolicyUnassigned(excursionId, policy.id()));

        verify(log, never()).save(org.mockito.ArgumentMatchers.any());
    }
}
