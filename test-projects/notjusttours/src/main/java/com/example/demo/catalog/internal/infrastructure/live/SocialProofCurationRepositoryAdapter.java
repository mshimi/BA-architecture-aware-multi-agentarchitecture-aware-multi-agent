package com.example.demo.catalog.internal.infrastructure.live;

import com.example.demo.catalog.internal.domain.live.SocialProofCuration;
import com.example.demo.catalog.internal.domain.live.SocialProofCurationRepository;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;

/** {@link SocialProofCurationRepository} over Spring Data JPA — the excursion id is the primary key. */
@Repository
class SocialProofCurationRepositoryAdapter implements SocialProofCurationRepository {

    private final SocialProofCurationJpaRepository jpa;

    SocialProofCurationRepositoryAdapter(SocialProofCurationJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public SocialProofCuration save(SocialProofCuration curation) {
        return jpa.save(curation);
    }

    @Override
    public Optional<SocialProofCuration> find(UUID excursionId) {
        return jpa.findById(excursionId);
    }
}
