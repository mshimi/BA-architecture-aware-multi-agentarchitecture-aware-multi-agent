package com.example.demo.media.internal.infrastructure;

import com.example.demo.media.internal.domain.StagedUpload;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Spring Data repository for {@link StagedUpload}. Package-private — used only by the adapter. */
interface StagedUploadJpaRepository extends JpaRepository<StagedUpload, UUID> {

    List<StagedUpload> findByStagedAtBefore(Instant cutoff);
}
