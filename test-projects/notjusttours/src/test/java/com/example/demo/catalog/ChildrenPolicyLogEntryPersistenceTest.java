package com.example.demo.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.catalog.internal.domain.excursion.children.ChildAgeBand;
import com.example.demo.catalog.internal.domain.excursion.children.ChildrenPolicy;
import com.example.demo.catalog.internal.domain.excursion.children.ChildrenPolicyUsage;
import com.example.demo.catalog.internal.domain.logs.childrenpolicies.ChildrenPolicyLogEntry;
import com.example.demo.catalog.internal.domain.logs.childrenpolicies.ChildrenPolicyLogEntryRepository;
import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/**
 * Persistence round-trip for {@link ChildrenPolicyLogEntry} against a real PostgreSQL (Testcontainers): proves
 * the {@code bands} {@code @JdbcTypeCode(SqlTypes.JSON)} column survives a write + reload through the Jackson-3
 * FormatMapper, and that {@link ChildrenPolicyLogEntry#deactivate()} persists the ACTIVE → INACTIVE flip.
 */
@SpringBootTest
class ChildrenPolicyLogEntryPersistenceTest {

    @Autowired
    ChildrenPolicyLogEntryRepository repository;

    @Autowired
    EntityManager em;

    @Test
    @Transactional
    void logEntryRoundTripsAndDeactivates() {
        UUID excursionId = UUID.randomUUID();
        ChildrenPolicy policy = ChildrenPolicy.create("Kids", ChildrenPolicyUsage.BOTH, List.of(
                new ChildAgeBand("infant", 0, 2, 0, 0),
                new ChildAgeBand("child", 3, 11, 50, 1)));

        repository.save(ChildrenPolicyLogEntry.activeFrom(excursionId, policy));
        em.flush();
        em.clear(); // reload from Postgres so the bands jsonb is deserialized through the FormatMapper

        ChildrenPolicyLogEntry loaded = repository.findById(policy.id()).orElseThrow();
        assertThat(loaded.excursionId()).isEqualTo(excursionId);
        assertThat(loaded.name()).isEqualTo("Kids");
        assertThat(loaded.usage()).isEqualTo(ChildrenPolicyUsage.BOTH);
        assertThat(loaded.bands()).hasSize(2);
        assertThat(loaded.bands().get(1).percentage()).isEqualTo(50);
        assertThat(loaded.state()).isEqualTo(ChildrenPolicyLogEntry.State.ACTIVE);
        assertThat(loaded.deactivatedAt()).isNull();

        loaded.deactivate();
        repository.save(loaded);
        em.flush();
        em.clear();

        ChildrenPolicyLogEntry after = repository.findById(policy.id()).orElseThrow();
        assertThat(after.state()).isEqualTo(ChildrenPolicyLogEntry.State.INACTIVE);
        assertThat(after.deactivatedAt()).isNotNull();
    }
}
