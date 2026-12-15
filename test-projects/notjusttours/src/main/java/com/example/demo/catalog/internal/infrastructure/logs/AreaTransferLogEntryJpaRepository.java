package com.example.demo.catalog.internal.infrastructure.logs;

import com.example.demo.catalog.internal.domain.logs.areatransfers.AreaTransferLogEntry;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Spring Data repository for {@link AreaTransferLogEntry}. Package-private — used only by the adapter. */
interface AreaTransferLogEntryJpaRepository extends JpaRepository<AreaTransferLogEntry, UUID> {
}