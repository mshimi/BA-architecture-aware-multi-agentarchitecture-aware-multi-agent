package com.example.demo.catalog.internal.infrastructure.logs;

import com.example.demo.catalog.internal.domain.logs.childrenpolicies.ChildrenPolicyLogEntry;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Spring Data repository for {@link ChildrenPolicyLogEntry}. Package-private — used only by the adapter. */
interface ChildrenPolicyLogEntryJpaRepository extends JpaRepository<ChildrenPolicyLogEntry, UUID> {
}
