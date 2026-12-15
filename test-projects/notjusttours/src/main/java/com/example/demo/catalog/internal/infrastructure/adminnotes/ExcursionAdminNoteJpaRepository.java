package com.example.demo.catalog.internal.infrastructure.adminnotes;

import com.example.demo.catalog.internal.domain.adminnotes.ExcursionAdminNote;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Spring Data repository for {@link ExcursionAdminNote}. Package-private — used only by the adapter. */
interface ExcursionAdminNoteJpaRepository extends JpaRepository<ExcursionAdminNote, UUID> {

    /** Oldest first, id as the same-timestamp tiebreak — a thread reads downward. */
    List<ExcursionAdminNote> findByExcursionIdOrderByCreatedAtAscIdAsc(UUID excursionId);
}
