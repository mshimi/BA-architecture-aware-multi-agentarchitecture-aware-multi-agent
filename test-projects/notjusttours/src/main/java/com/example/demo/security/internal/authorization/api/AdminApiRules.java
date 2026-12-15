package com.example.demo.security.internal.authorization.api;

import com.example.demo.security.internal.authorization.ApiSecurityRules;
import org.springframework.http.HttpMethod;
import org.springframework.security.authorization.AuthorizationManagers;
import org.springframework.security.authorization.AuthorityAuthorizationManager;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AuthorizeHttpRequestsConfigurer;
import com.example.demo.shared.web.AdminPermissionSource;
import org.springframework.stereotype.Component;

/**
 * Admin API surface ({@code /api/admin/**}) — restricted to the {@code ADMIN} role, and where a slice of it is
 * permission-gated, to admins holding that permission: managing the administrators themselves
 * ({@code /api/admin/admins/**}) needs {@code PERM_MANAGE_ADMINS}, and reading the audit trail
 * ({@code /api/admin/audit/**}) needs {@code PERM_VIEW_AUDIT_LOG} — the authorities the {@code admin} module's
 * grants are minted as. The specific rules come first — request matchers are consulted in order, and the generic
 * {@code /api/admin/**} line would otherwise answer for them. A {@code PERM_*} authority is only ever minted
 * beside {@code ROLE_ADMIN}, so demanding the permission alone is demanding both.
 */
@Component
class AdminApiRules implements ApiSecurityRules {

    @Override
    public void configure(AuthorizeHttpRequestsConfigurer<HttpSecurity>.AuthorizationManagerRequestMatcherRegistry authorize) {
        authorize.requestMatchers("/api/admin/admins/**")
                .hasAuthority(AdminPermissionSource.authority("MANAGE_ADMINS"));
        authorize.requestMatchers("/api/admin/audit/gyg/cleanup", "/api/admin/audit/gyg/cleanup/**")
                .access(AuthorizationManagers.allOf(
                        AuthorityAuthorizationManager.hasRole("ADMIN"),
                        AuthorityAuthorizationManager.hasAuthority(AdminPermissionSource.authority("DELETE_GYG_AUDIT"))));
        authorize.requestMatchers("/api/admin/audit/**")
                .hasAuthority(AdminPermissionSource.authority("VIEW_AUDIT_LOG"));
        authorize.requestMatchers(HttpMethod.GET, "/api/admin/registration-security/**")
                .access(AuthorizationManagers.allOf(
                        AuthorityAuthorizationManager.hasRole("ADMIN"),
                        AuthorityAuthorizationManager.hasAuthority(
                                AdminPermissionSource.authority("VIEW_REGISTRATION_SECURITY"))));
        authorize.requestMatchers("/api/admin/registration-security/**")
                .access(AuthorizationManagers.allOf(
                        AuthorityAuthorizationManager.hasRole("ADMIN"),
                        AuthorityAuthorizationManager.hasAuthority(
                                AdminPermissionSource.authority("MANAGE_REGISTRATION_SECURITY"))));
        authorize.requestMatchers("/api/admin/customers/cleanup", "/api/admin/customers/cleanup/**")
                .access(AuthorizationManagers.allOf(
                        AuthorityAuthorizationManager.hasRole("ADMIN"),
                        AuthorityAuthorizationManager.hasAuthority(
                                AdminPermissionSource.authority("DELETE_UNVERIFIED_CUSTOMERS"))));
        authorize.requestMatchers("/api/admin/catalog/channel-sources/**").hasAnyRole("ADMIN","SERVICE");
        authorize.requestMatchers("/api/admin/**").hasRole("ADMIN");
    }

    @Override
    public int getOrder() {
        return 20;
    }
}
