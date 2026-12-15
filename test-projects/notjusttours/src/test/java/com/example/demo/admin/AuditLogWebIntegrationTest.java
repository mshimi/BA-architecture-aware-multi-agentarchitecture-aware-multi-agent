package com.example.demo.admin;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.demo.admin.internal.domain.admin.Admin;
import com.example.demo.admin.internal.domain.admin.AdminRepository;
import com.example.demo.admin.internal.domain.auditlog.AuditAction;
import com.example.demo.admin.internal.domain.auditlog.AuditEntry;
import com.example.demo.admin.internal.domain.auditlog.AuditEntryRepository;
import com.example.demo.iam.AuthenticatedUser;
import com.example.demo.iam.Role;
import com.example.demo.security.TokenService;
import com.example.demo.shared.inputs.Email;
import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/**
 * The trail's one window end to end: the {@code VIEW_AUDIT_LOG} authority is the door (a bare ADMIN role
 * 403s — the permission enum's constant finally gates something), rows come newest first with the actor's
 * display name resolved in-module, and every lens narrows. {@code @Transactional} — rolls back, no residue.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AuditLogWebIntegrationTest {

    private static final String BASE = "/api/admin/audit";
    private static final UUID ACTOR = UUID.randomUUID();

    @Autowired
    MockMvc mockMvc;

    @Autowired
    TokenService tokenService;

    @Autowired
    AuditEntryRepository entries;

    @Autowired
    AdminRepository admins;

    @Autowired
    jakarta.persistence.EntityManager em;

    /**
     * The trail accumulates for real outside these tests — the backfill runner provisions admins at every
     * context boot and the listener (correctly) records it, and the reused test container keeps whatever
     * earlier runs committed. Clear the table inside this test's transaction (rolls back with it); the
     * production port has no delete on purpose, so this goes straight through the EntityManager.
     */
    @org.junit.jupiter.api.BeforeEach
    void cleanSlate() {
        em.createNativeQuery("delete from audit_entries").executeUpdate();
    }

    private String tokenWith(Set<String> permissions) {
        return "Bearer " + tokenService.issue(new AuthenticatedUser(
                UUID.randomUUID(), new Email("aud@example.com"), "Aud", Role.ADMIN, null, false), permissions);
    }

    private void seed() {
        admins.save(Admin.provision(ACTOR, "vera@example.com", "Vera Ops",
                Set.of(AdminPermission.MANAGE_CREDITS), null, Instant.parse("2026-09-01T08:00:00Z")));
        entries.save(AuditEntry.record(AuditAction.CREDIT_GRANTED, ACTOR, "CUSTOMER",
                "11111111-1111-1111-1111-111111111111", Map.of("amount", "25.00 EUR"),
                Instant.parse("2026-09-02T10:00:00Z"), "k-older"));
        entries.save(AuditEntry.record(AuditAction.BOOKING_BLOCKED, null, "BOOKING", "BKG-AUDIT1",
                Map.of(), Instant.parse("2026-09-04T10:00:00Z"), "k-newer"));
    }

    @Test
    void theRoleAloneDoesNotOpenTheTrail() throws Exception {
        mockMvc.perform(get(BASE).header("Authorization", tokenWith(Set.of())))
                .andExpect(status().isForbidden());
        mockMvc.perform(get(BASE).header("Authorization", tokenWith(Set.of("MANAGE_ADMINS"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void rowsComeNewestFirstWithTheActorsNameResolvedInModule() throws Exception {
        seed();

        mockMvc.perform(get(BASE).header("Authorization", tokenWith(Set.of("VIEW_AUDIT_LOG"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.items[0].action").value("BOOKING_BLOCKED"))
                .andExpect(jsonPath("$.items[0].actorId").doesNotExist()) // the platform acted
                .andExpect(jsonPath("$.items[0].targetId").value("BKG-AUDIT1"))
                .andExpect(jsonPath("$.items[1].action").value("CREDIT_GRANTED"))
                .andExpect(jsonPath("$.items[1].actorName").value("Vera Ops"))
                .andExpect(jsonPath("$.items[1].detail.amount").value("25.00 EUR"));
    }

    @Test
    void everyLensNarrows() throws Exception {
        seed();
        String auth = tokenWith(Set.of("VIEW_AUDIT_LOG"));

        mockMvc.perform(get(BASE).param("action", "CREDIT_GRANTED").header("Authorization", auth))
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].action").value("CREDIT_GRANTED"));

        mockMvc.perform(get(BASE).param("actorId", ACTOR.toString()).header("Authorization", auth))
                .andExpect(jsonPath("$.total").value(1));

        mockMvc.perform(get(BASE).param("targetId", "BKG-AUDIT1").header("Authorization", auth))
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].targetId").value("BKG-AUDIT1"));

        // Business-calendar days: the 3rd onward excludes the older row, includes the newer.
        mockMvc.perform(get(BASE).param("from", "2026-09-03").header("Authorization", auth))
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].action").value("BOOKING_BLOCKED"));
        mockMvc.perform(get(BASE).param("till", "2026-09-02").header("Authorization", auth))
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].action").value("CREDIT_GRANTED"));
    }

    @Test
    void anUnknownActionIsARequestError() throws Exception {
        mockMvc.perform(get(BASE).param("action", "NOT_A_THING")
                        .header("Authorization", tokenWith(Set.of("VIEW_AUDIT_LOG"))))
                .andExpect(status().isBadRequest());
    }
}
