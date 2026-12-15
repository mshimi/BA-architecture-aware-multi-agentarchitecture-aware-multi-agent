package com.example.demo.catalog.internal.infrastructure.logs;

import com.example.demo.catalog.internal.domain.logs.areatransfers.AreaTransferLogEntry;
import com.example.demo.catalog.internal.domain.logs.areatransfers.AreaTransferLogEntryRepository;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;

/**
 * Persistence adapter implementing {@link AreaTransferLogEntryRepository} over
 * {@link AreaTransferLogEntryJpaRepository}.
 */
@Repository
class AreaTransferLogEntryRepositoryAdapter implements AreaTransferLogEntryRepository {

    private final AreaTransferLogEntryJpaRepository jpa;

    AreaTransferLogEntryRepositoryAdapter(AreaTransferLogEntryJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public AreaTransferLogEntry save(AreaTransferLogEntry entry) {
        return jpa.save(entry);
    }

    @Override
    public Optional<AreaTransferLogEntry> findById(UUID id) {
        return jpa.findById(id);
    }
}
