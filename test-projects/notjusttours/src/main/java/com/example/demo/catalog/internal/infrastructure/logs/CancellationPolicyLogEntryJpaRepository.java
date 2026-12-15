package com.example.demo.catalog.internal.infrastructure.logs;

import com.example.demo.catalog.internal.domain.logs.cancellations.CancellationPolicyLogEntry;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Spring Data repository for {@link CancellationPolicyLogEntry}. Package-private — used only by the adapter. */
interface CancellationPolicyLogEntryJpaRepository extends JpaRepository<CancellationPolicyLogEntry, UUID> {
}
