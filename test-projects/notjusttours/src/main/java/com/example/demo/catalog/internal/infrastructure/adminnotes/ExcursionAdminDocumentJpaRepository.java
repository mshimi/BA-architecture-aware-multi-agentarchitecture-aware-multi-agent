package com.example.demo.catalog.internal.infrastructure.adminnotes;

import com.example.demo.catalog.internal.domain.adminnotes.ExcursionAdminDocument;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Spring Data repository for {@link ExcursionAdminDocument}. Package-private — used only by the adapter. */
interface ExcursionAdminDocumentJpaRepository extends JpaRepository<ExcursionAdminDocument, UUID> {

    /** Newest first, id as the same-timestamp tiebreak — the latest price list leads the library. */
    List<ExcursionAdminDocument> findByExcursionIdOrderByCreatedAtDescIdDesc(UUID excursionId);
}
