package com.example.demo.security.internal.authority;

import com.example.demo.iam.AuthenticatedUser;
import com.example.demo.iam.Role;
import com.example.demo.shared.web.AdminPermissionSource;
import java.util.Set;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * The security module's one door to an administrator's permissions — the {@link AdminPermissionSource} port the
 * {@code admin} module implements, behind an {@link ObjectProvider} so this module still boots without it (a
 * standalone {@code security} test, or before the admin module existed): no source means no permissions, which
 * is exactly the role-only behaviour of before. Only an {@link Role#ADMIN} is ever asked about; every other role
 * has none by definition.
 */
@Component
public class AdminPermissionResolver {

    private final ObjectProvider<AdminPermissionSource> source;

    public AdminPermissionResolver(ObjectProvider<AdminPermissionSource> source) {
        this.source = source;
    }

    /** The codes granted to this user — empty unless they are an admin the source knows. */
    public Set<String> permissionCodesOf(AuthenticatedUser user) {
        if (user == null || user.role() != Role.ADMIN) {
            return Set.of();
        }
        AdminPermissionSource available = source.getIfAvailable();
        return available == null ? Set.of() : available.permissionCodesOf(user.userId());
    }

    /** Every code that exists — for a principal that is to be minted all-powerful (the dev admin). */
    public Set<String> allPermissionCodes() {
        AdminPermissionSource available = source.getIfAvailable();
        return available == null ? Set.of() : available.allPermissionCodes();
    }
}
