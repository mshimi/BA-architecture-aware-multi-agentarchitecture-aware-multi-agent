package com.example.demo.admin.internal.infrastructure;

import com.example.demo.admin.internal.domain.admin.Admin;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Spring Data repository for {@link Admin}. Package-private — used only by the adapter. */
interface AdminJpaRepository extends JpaRepository<Admin, UUID> {

    /**
     * How many ACTIVE admins hold the permission — a jsonb containment test over the {@code permissions} document
     * (an array of enum names), so {@code json} is {@code ["MANAGE_ADMINS"]}. Postgres-only, as is the column.
     */
    @Query(value = "select count(*) from admins a where a.status = 'ACTIVE' and a.permissions @> cast(:json as jsonb)",
            nativeQuery = true)
    long countActiveWithPermission(@Param("json") String json);
}
