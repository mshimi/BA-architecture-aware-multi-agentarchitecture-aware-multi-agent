package com.example.demo.catalog.internal.domain.live;

import java.util.Optional;
import java.util.UUID;

/**
 * Persistence port for {@link SocialProofCuration} — one row per curated excursion, none for the rest
 * (the provider treats an absent row as all-zero curation). Implemented over JPA in
 * {@code internal.infrastructure.live}.
 */
public interface SocialProofCurationRepository {

    SocialProofCuration save(SocialProofCuration curation);

    Optional<SocialProofCuration> find(UUID excursionId);
}
