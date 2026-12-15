package com.example.demo.media.internal.infrastructure;

import com.example.demo.media.internal.domain.StagedUpload;
import com.example.demo.media.internal.domain.StagedUploadRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;

/** Persistence adapter implementing {@link StagedUploadRepository} over {@link StagedUploadJpaRepository}. */
@Repository
class StagedUploadRepositoryAdapter implements StagedUploadRepository {

    private final StagedUploadJpaRepository jpa;

    StagedUploadRepositoryAdapter(StagedUploadJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public StagedUpload save(StagedUpload staged) {
        return jpa.save(staged);
    }

    @Override
    public Optional<StagedUpload> findById(UUID id) {
        return jpa.findById(id);
    }

    @Override
    public void deleteById(UUID id) {
        jpa.deleteById(id);
    }

    @Override
    public List<StagedUpload> findStagedBefore(Instant cutoff) {
        return jpa.findByStagedAtBefore(cutoff);
    }
}
