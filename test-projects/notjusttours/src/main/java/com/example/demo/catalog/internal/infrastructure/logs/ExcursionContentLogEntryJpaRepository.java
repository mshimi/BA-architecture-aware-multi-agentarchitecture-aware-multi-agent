package com.example.demo.catalog.internal.infrastructure.logs;

import com.example.demo.catalog.internal.domain.logs.content.ExcursionContentLogEntry;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Spring Data repository for {@link ExcursionContentLogEntry}. Package-private — used only by the adapter. */
interface ExcursionContentLogEntryJpaRepository extends JpaRepository<ExcursionContentLogEntry, UUID> {
}
