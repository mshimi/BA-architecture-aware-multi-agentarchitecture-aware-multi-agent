package com.example.demo.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.catalog.internal.domain.excursion.cancellation.CancellationPolicy;
import com.example.demo.catalog.internal.domain.excursion.cancellation.CancellationTier;
import com.example.demo.catalog.internal.domain.logs.cancellations.CancellationPolicyLogEntry;
import com.example.demo.catalog.internal.domain.logs.cancellations.CancellationPolicyLogEntryRepository;
import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/**
 * Persistence round-trip for {@link CancellationPolicyLogEntry} against a real PostgreSQL (Testcontainers):
 * proves the {@code tiers} {@code @JdbcTypeCode(SqlTypes.JSON)} column survives a write + reload through the
 * Jackson-3 FormatMapper, and that {@link CancellationPolicyLogEntry#deactivate()} persists the ACTIVE → INACTIVE
 * flip.
 */
@SpringBootTest
class CancellationPolicyLogEntryPersistenceTest {

    @Autowired
    CancellationPolicyLogEntryRepository repository;

    @Autowired
    EntityManager em;

    @Test
    @Transactional
    void logEntryRoundTripsAndDeactivates() {
        UUID excursionId = UUID.randomUUID();
        CancellationPolicy policy = CancellationPolicy.create("Standard", "Free up to 48h before departure",
                List.of(new CancellationTier(48, 100, 0), new CancellationTier(24, 50, 0)));

        repository.save(CancellationPolicyLogEntry.activeFrom(excursionId, policy));
        em.flush();
        em.clear(); // reload from Postgres so the tiers jsonb is deserialized through the FormatMapper

        CancellationPolicyLogEntry loaded = repository.findById(policy.id()).orElseThrow();
        assertThat(loaded.excursionId()).isEqualTo(excursionId);
        assertThat(loaded.name()).isEqualTo("Standard");
        assertThat(loaded.notes()).isEqualTo("Free up to 48h before departure");
        assertThat(loaded.tiers()).hasSize(2);
        assertThat(loaded.tiers().get(0).hoursBeforeDeparture()).isEqualTo(48);
        assertThat(loaded.tiers().get(0).refundPercent()).isEqualTo(100);
        assertThat(loaded.state()).isEqualTo(CancellationPolicyLogEntry.State.ACTIVE);
        assertThat(loaded.deactivatedAt()).isNull();

        loaded.deactivate();
        repository.save(loaded);
        em.flush();
        em.clear();

        CancellationPolicyLogEntry after = repository.findById(policy.id()).orElseThrow();
        assertThat(after.state()).isEqualTo(CancellationPolicyLogEntry.State.INACTIVE);
        assertThat(after.deactivatedAt()).isNotNull();
    }
}
