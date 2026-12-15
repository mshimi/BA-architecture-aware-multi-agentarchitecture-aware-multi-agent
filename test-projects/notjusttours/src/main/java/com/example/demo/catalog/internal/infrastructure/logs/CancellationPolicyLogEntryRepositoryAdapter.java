package com.example.demo.catalog.internal.infrastructure.logs;

import com.example.demo.catalog.internal.domain.logs.cancellations.CancellationPolicyLogEntry;
import com.example.demo.catalog.internal.domain.logs.cancellations.CancellationPolicyLogEntryRepository;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;

/**
 * Persistence adapter implementing {@link CancellationPolicyLogEntryRepository} over
 * {@link CancellationPolicyLogEntryJpaRepository}.
 */
@Repository
class CancellationPolicyLogEntryRepositoryAdapter implements CancellationPolicyLogEntryRepository {

    private final CancellationPolicyLogEntryJpaRepository jpa;

    CancellationPolicyLogEntryRepositoryAdapter(CancellationPolicyLogEntryJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public CancellationPolicyLogEntry save(CancellationPolicyLogEntry entry) {
        return jpa.save(entry);
    }

    @Override
    public Optional<CancellationPolicyLogEntry> findById(UUID id) {
        return jpa.findById(id);
    }
}
