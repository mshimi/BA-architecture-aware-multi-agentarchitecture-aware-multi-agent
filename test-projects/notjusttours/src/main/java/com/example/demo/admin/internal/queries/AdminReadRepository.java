package com.example.demo.admin.internal.queries;

import com.example.demo.admin.internal.domain.admin.Admin;
import com.example.demo.admin.internal.domain.admin.AdminStatus;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/**
 * Read-only Spring Data repository for the admin list — a JPQL query over the aggregate itself, because the table
 * is a handful of staff rows and its one JSON column (the permissions) is exactly what the list shows. Separate
 * from the command-side repository (CQRS); no save / delete. Package-private: used only by
 * {@link AdminAccountQueries}.
 */
interface AdminReadRepository extends Repository<Admin, UUID> {

    /**
     * Filter by an already-lowercased {@code like} pattern over email and display name (null ⇒ no text filter) and
     * an optional status; sorting comes from the {@link Pageable}.
     */
    @Query("select a from Admin a "
            + "where (:pattern is null or lower(a.email) like :pattern or lower(coalesce(a.displayName, '')) like :pattern) "
            + "and (:status is null or a.status = :status)")
    Page<Admin> search(@Param("pattern") String pattern, @Param("status") AdminStatus status, Pageable pageable);

    Optional<Admin> findById(UUID userId);
}
