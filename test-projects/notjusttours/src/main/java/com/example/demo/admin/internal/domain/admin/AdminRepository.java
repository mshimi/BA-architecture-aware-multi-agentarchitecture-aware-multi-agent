package com.example.demo.admin.internal.domain.admin;

import com.example.demo.admin.AdminPermission;
import java.util.Optional;
import java.util.UUID;

/**
 * Domain repository (port) for the {@link Admin} aggregate. Framework-agnostic — an adapter under
 * {@code internal/infrastructure} implements it over Spring Data JPA. No delete: an admin is revoked, never removed.
 */
public interface AdminRepository {

    Admin save(Admin admin);

    /** The admin record for this iam user id, if one was ever provisioned (revoked ones included). */
    Optional<Admin> findById(UUID userId);

    /**
     * How many ACTIVE admins hold {@code permission} — the count behind the lockout rule: the last holder of
     * {@code MANAGE_ADMINS} can neither be revoked nor stripped of it, or nobody could manage admins again.
     */
    long countActiveWith(AdminPermission permission);
}
