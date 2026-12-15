package com.example.demo.catalog.internal.infrastructure.logs;

import com.example.demo.catalog.internal.domain.logs.childrenpolicies.ChildrenPolicyLogEntry;
import com.example.demo.catalog.internal.domain.logs.childrenpolicies.ChildrenPolicyLogEntryRepository;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;

/**
 * Persistence adapter implementing {@link ChildrenPolicyLogEntryRepository} over
 * {@link ChildrenPolicyLogEntryJpaRepository}.
 */
@Repository
class ChildrenPolicyLogEntryRepositoryAdapter implements ChildrenPolicyLogEntryRepository {

    private final ChildrenPolicyLogEntryJpaRepository jpa;

    ChildrenPolicyLogEntryRepositoryAdapter(ChildrenPolicyLogEntryJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public ChildrenPolicyLogEntry save(ChildrenPolicyLogEntry entry) {
        return jpa.save(entry);
    }

    @Override
    public Optional<ChildrenPolicyLogEntry> findById(UUID id) {
        return jpa.findById(id);
    }
}
