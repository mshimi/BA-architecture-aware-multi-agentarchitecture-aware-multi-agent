package com.example.demo.catalog.internal.infrastructure.live;

import com.example.demo.catalog.internal.domain.live.SocialProofCuration;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Spring Data backing store for {@link SocialProofCuration} — used only by its adapter. */
interface SocialProofCurationJpaRepository extends JpaRepository<SocialProofCuration, UUID> {
}
