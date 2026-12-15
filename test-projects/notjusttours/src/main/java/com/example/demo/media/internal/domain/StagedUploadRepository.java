package com.example.demo.media.internal.domain;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Domain repository (port) for {@link StagedUpload}. Implemented by an adapter under
 * {@code internal/infrastructure} over Spring Data JPA.
 */
public interface StagedUploadRepository {

    StagedUpload save(StagedUpload staged);

    Optional<StagedUpload> findById(UUID id);

    void deleteById(UUID id);

    /** Staged uploads created before {@code cutoff} — used by the recovery job to re-process stragglers. */
    List<StagedUpload> findStagedBefore(Instant cutoff);
}
