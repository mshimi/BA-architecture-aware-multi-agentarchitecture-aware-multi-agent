package com.example.demo.catalog.internal.domain.logs.cancellations;

import java.util.Optional;
import java.util.UUID;

/**
 * Domain repository (port) for the {@link CancellationPolicyLogEntry} history aggregate, keyed by the
 * cancellation policy's id. Implemented by an adapter under {@code internal/infrastructure} over Spring Data JPA.
 */
public interface CancellationPolicyLogEntryRepository {

    CancellationPolicyLogEntry save(CancellationPolicyLogEntry entry);

    Optional<CancellationPolicyLogEntry> findById(UUID id);
}
