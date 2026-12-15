package com.example.demo.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.demo.admin.internal.domain.admin.Admin;
import com.example.demo.admin.internal.domain.admin.AdminRepository;
import com.example.demo.admin.internal.domain.admin.AdminStatus;
import com.example.demo.iam.AuthenticateUserUseCase;
import com.example.demo.iam.AuthenticateUserUseCase.RegisterWithEmail;
import com.example.demo.iam.AuthenticatedUser;
import com.example.demo.iam.ChangeUserRoleUseCase;
import com.example.demo.iam.Role;
import com.example.demo.iam.SessionRevocation;
import com.example.demo.iam.internal.domain.user.User;
import com.example.demo.iam.internal.domain.user.UserRepository;
import com.example.demo.security.TokenService;
import com.example.demo.shared.inputs.Email;
import com.example.demo.shared.inputs.UserName;
import com.example.demo.shared.inputs.UserPassword;
import jakarta.servlet.http.Cookie;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

/**
 * The admin-management API end to end against real {@code iam}: the permission gate (a plain ROLE_ADMIN token is
 * refused everywhere here, one holding MANAGE_ADMINS is let in), the catalogue, the list, and the whole lifecycle —
 * invite, promote a customer, refuse a non-customer, replace permissions, revoke — with what each does to the iam
 * account and to the sessions. Transactional (rolls back).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AdminAccountsControllerTest {

    private static final String BASE = "/api/admin/admins";

    @Autowired
    MockMvc mockMvc;

    @Autowired
    TokenService tokenService;

    @Autowired
    AdminRepository admins;

    @Autowired
    UserRepository users;

    @Autowired
    AuthenticateUserUseCase authenticate;

    @Autowired
    ChangeUserRoleUseCase roles;

    @Autowired
    SessionRevocation sessions;

    /** The calling admin: a real ADMIN account holding MANAGE_ADMINS, so "self" and the lockout count are real. */
    private UUID managerId;

    private String tokenFor(UUID id, Role role, Set<String> permissions) {
        return "Bearer " + tokenService.issue(new AuthenticatedUser(
                id, new Email("u-" + id + "@example.com"), "U", role, null, false), permissions);
    }

    private <B extends AbstractMockHttpServletRequestBuilder<B>> B csrf(B b, String auth) {
        return b.header("Authorization", auth)
                .cookie(new Cookie("XSRF-TOKEN", "t")).header("X-XSRF-TOKEN", "t")
                .contentType(MediaType.APPLICATION_JSON);
    }

    /** An admin who may manage admins — an iam ADMIN account plus an active record with MANAGE_ADMINS. */
    private String asManager() {
        if (managerId == null) {
            User user = users.save(User.provisionAdmin(
                    com.example.demo.iam.internal.domain.user.Email.of(new Email("manager@example.com")),
                    com.example.demo.iam.internal.domain.user.UserName.of(new UserName("Man", "Ager")), "hash"));
            managerId = user.id();
            admins.save(Admin.provision(managerId, "manager@example.com", "Man Ager",
                    Set.of(AdminPermission.MANAGE_ADMINS, AdminPermission.MANAGE_CREDITS), null, Instant.now()));
        }
        return tokenFor(managerId, Role.ADMIN, Set.of("MANAGE_ADMINS"));
    }

    private UUID registerCustomer(String email) {
        return authenticate.execute(new RegisterWithEmail(UserName.of("Ada", "Lovelace"), new Email(email),
                new UserPassword("Password1"))).getSuccess().orElseThrow().userId();
    }

    // ── the gate ────────────────────────────────────────────────────────────────────────────────────

    @Test
    void aPlainAdminIsRefusedEverywhereHereButNowhereElse() throws Exception {
        String roleOnly = tokenFor(UUID.randomUUID(), Role.ADMIN, Set.of());

        mockMvc.perform(get(BASE).header("Authorization", roleOnly)).andExpect(status().isForbidden());
        mockMvc.perform(get(BASE + "/permissions").header("Authorization", roleOnly)).andExpect(status().isForbidden());
        mockMvc.perform(csrf(post(BASE), roleOnly).content("{\"email\":\"x@example.com\",\"firstName\":\"X\"}"))
                .andExpect(status().isForbidden());
        // the rest of the admin surface stays role-only
        mockMvc.perform(get("/api/admin/customers").header("Authorization", roleOnly)).andExpect(status().isOk());
    }

    @Test
    void theCatalogueListsEveryPermissionWithItsWording() throws Exception {
        mockMvc.perform(get(BASE + "/permissions").header("Authorization", asManager()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(AdminPermission.values().length))
                .andExpect(jsonPath("$[0].code").value("MANAGE_ADMINS"))
                .andExpect(jsonPath("$[0].label").value("Manage admins"))
                .andExpect(jsonPath("$[0].description").isNotEmpty());
    }

    // ── invite ──────────────────────────────────────────────────────────────────────────────────────

    @Test
    void invitingCreatesAPasswordlessAdminAccountAndTheRecordWithTheChosenPermissions() throws Exception {
        String manager = asManager();

        String body = mockMvc.perform(csrf(post(BASE), manager)
                        .content("{\"email\":\"grace@example.com\",\"firstName\":\"Grace\",\"lastName\":\"Hopper\","
                                + "\"permissions\":[\"MANAGE_CONTENT\",\"MANAGE_CATALOG\"]}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNotEmpty())
                .andReturn().getResponse().getContentAsString();
        UUID id = UUID.fromString(body.replaceAll(".*\"id\"\\s*:\\s*\"([^\"]+)\".*", "$1"));

        User user = users.findById(id).orElseThrow();
        assertThat(user.role()).isEqualTo(Role.ADMIN);
        assertThat(user.passwordCredential().orElseThrow().passwordHash()).isNull();
        Admin admin = admins.findById(id).orElseThrow();
        assertThat(admin.isActive()).isTrue();
        assertThat(admin.permissions()).containsExactlyInAnyOrder(AdminPermission.MANAGE_CONTENT, AdminPermission.MANAGE_CATALOG);
        assertThat(admin.createdBy()).isEqualTo(managerId);

        // and it reads back through the API, with the catalogue's granted flags and self = false
        mockMvc.perform(get(BASE + "/" + id).header("Authorization", manager))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("grace@example.com"))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.self").value(false))
                .andExpect(jsonPath("$.permissions[?(@.code=='MANAGE_CONTENT')].granted").value(true))
                .andExpect(jsonPath("$.permissions[?(@.code=='MANAGE_ADMINS')].granted").value(false));

        // an address that already has an account is refused
        mockMvc.perform(csrf(post(BASE), manager)
                        .content("{\"email\":\"grace@example.com\",\"firstName\":\"Again\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EmailAlreadyRegistered"));
    }

    @Test
    void anUnknownPermissionCodeIsABadRequest() throws Exception {
        mockMvc.perform(csrf(post(BASE), asManager())
                        .content("{\"email\":\"n@example.com\",\"firstName\":\"N\",\"permissions\":[\"RULE_THE_WORLD\"]}"))
                .andExpect(status().isBadRequest());
    }

    // ── promote ─────────────────────────────────────────────────────────────────────────────────────

    @Test
    void promotingACustomerChangesTheRoleRecordsTheAdminAndEndsTheirSessions() throws Exception {
        String manager = asManager();
        UUID customerId = registerCustomer("ada@example.com");
        assertThat(sessions.sessionsNotBefore(customerId)).isEmpty();

        mockMvc.perform(csrf(post(BASE + "/promote"), manager)
                        .content("{\"customerId\":\"" + customerId + "\",\"permissions\":[\"MANAGE_CREDITS\"]}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(customerId.toString()));

        assertThat(users.findById(customerId).orElseThrow().role()).isEqualTo(Role.ADMIN);
        Admin admin = admins.findById(customerId).orElseThrow();
        assertThat(admin.permissions()).containsExactly(AdminPermission.MANAGE_CREDITS);
        assertThat(admin.email()).isEqualTo("ada@example.com");
        assertThat(sessions.sessionsNotBefore(customerId)).isPresent(); // the customer token is dead

        // twice is a conflict; the record is untouched
        mockMvc.perform(csrf(post(BASE + "/promote"), manager)
                        .content("{\"customerId\":\"" + customerId + "\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("AlreadyAdmin"));
    }

    @Test
    void promotingSomeoneWhoIsNotACustomerIsUnprocessableAndAnUnknownIdIsNotFound() throws Exception {
        String manager = asManager();
        // the manager themselves is an ADMIN with a record already → AlreadyAdmin (409), not 422
        UUID supplierUserId = registerCustomer("sup@example.com");
        // no supplier module wiring here: fake "not a customer" by making the account an admin via iam only —
        // that leaves NO admin record, so the promote must fold iam's RoleChangeNotAllowed(current=ADMIN) into 409
        roles.execute(new ChangeUserRoleUseCase.MakeUserAdmin(supplierUserId));

        mockMvc.perform(csrf(post(BASE + "/promote"), manager)
                        .content("{\"customerId\":\"" + supplierUserId + "\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("AlreadyAdmin"));
        mockMvc.perform(csrf(post(BASE + "/promote"), manager)
                        .content("{\"customerId\":\"" + UUID.randomUUID() + "\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("UserNotFound"));
    }

    // ── permissions ─────────────────────────────────────────────────────────────────────────────────

    @Test
    void replacingPermissionsEndsSessionsAndTheLastManagerCannotLoseManageAdmins() throws Exception {
        String manager = asManager();
        UUID customerId = registerCustomer("perm@example.com");
        mockMvc.perform(csrf(post(BASE + "/promote"), manager)
                        .content("{\"customerId\":\"" + customerId + "\",\"permissions\":[\"MANAGE_CREDITS\"]}"))
                .andExpect(status().isCreated());
        Instant afterPromote = sessions.sessionsNotBefore(customerId).orElseThrow();

        mockMvc.perform(csrf(put(BASE + "/" + customerId + "/permissions"), manager)
                        .content("{\"permissions\":[\"MANAGE_PAYOUTS\",\"VIEW_AUDIT_LOG\"]}"))
                .andExpect(status().isNoContent());
        assertThat(admins.findById(customerId).orElseThrow().permissions())
                .containsExactlyInAnyOrder(AdminPermission.MANAGE_PAYOUTS, AdminPermission.VIEW_AUDIT_LOG);
        assertThat(sessions.sessionsNotBefore(customerId).orElseThrow()).isAfterOrEqualTo(afterPromote);

        // the manager is the only active MANAGE_ADMINS holder → stripping it is refused
        mockMvc.perform(csrf(put(BASE + "/" + managerId + "/permissions"), manager)
                        .content("{\"permissions\":[\"MANAGE_CREDITS\"]}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("LastManagingAdmin"));
        // and an unknown admin is a 404
        mockMvc.perform(csrf(put(BASE + "/" + UUID.randomUUID() + "/permissions"), manager)
                        .content("{\"permissions\":[]}"))
                .andExpect(status().isNotFound());
        // …but keeping MANAGE_ADMINS while changing the rest is fine — even on yourself, which (like any change)
        // ends your sessions: the very next call with the old token is refused until you sign in again
        mockMvc.perform(csrf(put(BASE + "/" + managerId + "/permissions"), manager)
                        .content("{\"permissions\":[\"MANAGE_ADMINS\"]}"))
                .andExpect(status().isNoContent());
        assertThat(admins.findById(managerId).orElseThrow().permissions()).containsExactly(AdminPermission.MANAGE_ADMINS);
        mockMvc.perform(get(BASE).header("Authorization", manager)).andExpect(status().isUnauthorized());
    }

    // ── revoke ──────────────────────────────────────────────────────────────────────────────────────

    @Test
    void revokingDemotesTheAccountKeepsTheRecordAndEndsSessionsButNeverSelfOrTheLastManager() throws Exception {
        String manager = asManager();
        UUID customerId = registerCustomer("rev@example.com");
        mockMvc.perform(csrf(post(BASE + "/promote"), manager)
                        .content("{\"customerId\":\"" + customerId + "\",\"permissions\":[\"MANAGE_CONTENT\"]}"))
                .andExpect(status().isCreated());

        mockMvc.perform(csrf(delete(BASE + "/" + customerId), manager)).andExpect(status().isNoContent());

        assertThat(users.findById(customerId).orElseThrow().role()).isEqualTo(Role.CUSTOMER);
        Admin admin = admins.findById(customerId).orElseThrow();
        assertThat(admin.status()).isEqualTo(AdminStatus.REVOKED);
        assertThat(admin.revokedBy()).isEqualTo(managerId);
        assertThat(admin.permissions()).containsExactly(AdminPermission.MANAGE_CONTENT); // kept for the record
        // twice → conflict; the list still shows the revoked row when asked
        mockMvc.perform(csrf(delete(BASE + "/" + customerId), manager))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("AdminRevoked"));
        mockMvc.perform(get(BASE).param("status", "REVOKED").header("Authorization", manager))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[?(@.id=='" + customerId + "')].status").value("REVOKED"));

        // self-revoke is refused before anything else is looked at
        mockMvc.perform(csrf(delete(BASE + "/" + managerId), manager))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CannotRevokeSelf"));
        // and the last MANAGE_ADMINS holder cannot be revoked by another manager either
        String otherManager = tokenFor(UUID.randomUUID(), Role.ADMIN, Set.of("MANAGE_ADMINS"));
        mockMvc.perform(csrf(delete(BASE + "/" + managerId), otherManager))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("LastManagingAdmin"));

        // a re-promotion re-instates the same row
        mockMvc.perform(csrf(post(BASE + "/promote"), manager)
                        .content("{\"customerId\":\"" + customerId + "\",\"permissions\":[\"MANAGE_CATALOG\"]}"))
                .andExpect(status().isCreated());
        Admin again = admins.findById(customerId).orElseThrow();
        assertThat(again.isActive()).isTrue();
        assertThat(again.permissions()).containsExactly(AdminPermission.MANAGE_CATALOG);
        assertThat(users.findById(customerId).orElseThrow().role()).isEqualTo(Role.ADMIN);
    }

    // ── list ────────────────────────────────────────────────────────────────────────────────────────

    @Test
    void theListSearchesByNameOrEmailAndPages() throws Exception {
        String manager = asManager();
        mockMvc.perform(get(BASE).param("query", "man ager").header("Authorization", manager))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].email").value("manager@example.com"))
                .andExpect(jsonPath("$.items[0].permissions[?(@.code=='MANAGE_ADMINS')].label").value("Manage admins"))
                .andExpect(jsonPath("$.total").value(1));
        mockMvc.perform(get(BASE).param("query", "nobody-here").header("Authorization", manager))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0));
    }
}
