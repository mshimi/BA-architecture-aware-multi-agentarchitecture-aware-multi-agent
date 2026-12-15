package com.example.demo.admin.internal.queries;

import com.example.demo.admin.AdminPermission;
import com.example.demo.admin.internal.domain.admin.Admin;
import com.example.demo.admin.internal.domain.admin.AdminRepository;
import com.example.demo.shared.web.AdminPermissionSource;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * The {@code admin} module's answer to the security layer's {@link AdminPermissionSource} port: what an admin may
 * do, as codes, read at sign-in when the token is minted. Only an ACTIVE record grants anything — a revoked admin
 * whose token somehow still says ROLE_ADMIN gets a fresh token with no permissions, never with the old ones.
 */
@Component
@Transactional(readOnly = true)
class AdminPermissionSourceAdapter implements AdminPermissionSource {

    private final AdminRepository admins;

    AdminPermissionSourceAdapter(AdminRepository admins) {
        this.admins = admins;
    }

    @Override
    public Set<String> permissionCodesOf(UUID adminUserId) {
        return admins.findById(adminUserId)
                .filter(Admin::isActive)
                .map(admin -> admin.permissions().stream().map(AdminPermission::code)
                        .collect(Collectors.toUnmodifiableSet()))
                .orElse(Set.of());
    }

    @Override
    public Set<String> allPermissionCodes() {
        return AdminPermission.all().stream().map(AdminPermission::code).collect(Collectors.toUnmodifiableSet());
    }
}
