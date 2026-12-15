package com.example.demo.security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.demo.admin.AdminPermission;
import com.example.demo.admin.internal.domain.admin.Admin;
import com.example.demo.admin.internal.domain.admin.AdminRepository;
import com.example.demo.iam.AuthenticatedUser;
import com.example.demo.iam.Role;
import com.example.demo.shared.inputs.Email;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/**
 * {@code /api/me} reports an administrator's granted permissions — read back from the token, so what the console
 * shows is exactly what the security rules will honour — and an empty list for everyone else. And the token itself
 * gets those permissions from the {@code admin} module at mint time: an admin with a record is minted with its
 * codes, one without is role-only.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class MePermissionsIntegrationTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    TokenService tokenService;

    @Autowired
    AdminRepository admins;

    @Test
    void anAdminsPermissionsAreMintedFromTheirRecordAndReportedOnMe() throws Exception {
        UUID adminId = UUID.randomUUID();
        admins.save(Admin.provision(adminId, "boss@example.com", "Boss",
                Set.of(AdminPermission.MANAGE_CREDITS, AdminPermission.MANAGE_ADMINS), null, Instant.now()));
        String token = tokenService.issue(new AuthenticatedUser(
                adminId, new Email("boss@example.com"), "Boss", Role.ADMIN, null, false)); // resolved, not given

        mockMvc.perform(get("/api/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("ADMIN"))
                .andExpect(jsonPath("$.permissions").isArray())
                .andExpect(jsonPath("$.permissions[0]").value("MANAGE_ADMINS"))   // sorted
                .andExpect(jsonPath("$.permissions[1]").value("MANAGE_CREDITS"))
                .andExpect(jsonPath("$.permissions.length()").value(2));
    }

    @Test
    void anAdminWithoutARecordAndAnyOtherRoleReportNoPermissions() throws Exception {
        String unknownAdmin = tokenService.issue(new AuthenticatedUser(
                UUID.randomUUID(), new Email("ghost@example.com"), "Ghost", Role.ADMIN, null, false));
        String customer = tokenService.issue(new AuthenticatedUser(
                UUID.randomUUID(), new Email("c@example.com"), "Cara", Role.CUSTOMER, null, false));

        mockMvc.perform(get("/api/me").header("Authorization", "Bearer " + unknownAdmin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.permissions").isEmpty());
        mockMvc.perform(get("/api/me").header("Authorization", "Bearer " + customer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.permissions").isEmpty());
    }

    /** A revoked admin's record grants nothing — a fresh token for them carries no permissions. */
    @Test
    void aRevokedAdminIsMintedRoleOnly() throws Exception {
        UUID adminId = UUID.randomUUID();
        Admin admin = Admin.provision(adminId, "ex@example.com", "Ex", Set.of(AdminPermission.MANAGE_ADMINS), null,
                Instant.now());
        admin.revoke(null, Instant.now());
        admins.save(admin);
        String token = tokenService.issue(new AuthenticatedUser(
                adminId, new Email("ex@example.com"), "Ex", Role.ADMIN, null, false));

        mockMvc.perform(get("/api/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.permissions").isEmpty());
    }
}
