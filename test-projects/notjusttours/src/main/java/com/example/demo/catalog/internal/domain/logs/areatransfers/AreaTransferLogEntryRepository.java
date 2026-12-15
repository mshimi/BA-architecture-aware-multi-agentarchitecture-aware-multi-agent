package com.example.demo.catalog.internal.domain.logs.areatransfers;

import java.util.Optional;
import java.util.UUID;

/**
 * Domain repository (port) for the {@link AreaTransferLogEntry} history aggregate, keyed by the transfer
 * rule's id. Implemented by an adapter under {@code internal/infrastructure} over Spring Data JPA.
 */
public interface AreaTransferLogEntryRepository {

    AreaTransferLogEntry save(AreaTransferLogEntry entry);

    Optional<AreaTransferLogEntry> findById(UUID id);
}