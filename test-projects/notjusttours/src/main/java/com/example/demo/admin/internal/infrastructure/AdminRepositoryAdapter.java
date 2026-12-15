package com.example.demo.admin.internal.infrastructure;

import com.example.demo.admin.AdminPermission;
import com.example.demo.admin.internal.domain.admin.Admin;
import com.example.demo.admin.internal.domain.admin.AdminRepository;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;

/**
 * Persistence adapter implementing {@link AdminRepository} over the Spring Data {@link AdminJpaRepository}. The
 * only place the JPA repository is used.
 */
@Repository
class AdminRepositoryAdapter implements AdminRepository {

    private final AdminJpaRepository jpa;

    AdminRepositoryAdapter(AdminJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public Admin save(Admin admin) {
        return jpa.save(admin);
    }

    @Override
    public Optional<Admin> findById(UUID userId) {
        return jpa.findById(userId);
    }

    @Override
    public long countActiveWith(AdminPermission permission) {
        return jpa.countActiveWithPermission("[\"" + permission.code() + "\"]");
    }
}
