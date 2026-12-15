package com.example.demo.catalog.internal.domain.logs.childrenpolicies;

import java.util.Optional;
import java.util.UUID;

/**
 * Domain repository (port) for the {@link ChildrenPolicyLogEntry} history aggregate, keyed by the children
 * policy's id. Implemented by an adapter under {@code internal/infrastructure} over Spring Data JPA.
 */
public interface ChildrenPolicyLogEntryRepository {

    ChildrenPolicyLogEntry save(ChildrenPolicyLogEntry entry);

    Optional<ChildrenPolicyLogEntry> findById(UUID id);
}
