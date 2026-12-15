package com.example.demo.iam;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.example.demo.iam.internal.domain.user.User;
import com.example.demo.iam.internal.domain.user.UserRepository;
import com.example.demo.iam.internal.domain.user.UserState;
import com.example.demo.iam.internal.application.cleanup.DeleteSelectedCleanupAccount;
import com.example.demo.iam.internal.domain.cleanup.CleanupWindow;
import com.example.demo.iam.internal.infrastructure.cleanup.CleanupSelectionRepository;
import com.example.demo.security.TokenService;
import com.example.demo.shared.inputs.Email;
import com.example.demo.shared.inputs.UserName;
import jakarta.persistence.EntityManager;
import java.util.Set;
import java.util.List;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class RegistrationAccountWebTest {

    private static final String BASE = "/api/admin/registration-security/accounts/";
    private static final String VIEW = "VIEW_REGISTRATION_SECURITY";
    @Autowired MockMvc mvc;
    @Autowired TokenService tokens;
    @Autowired UserRepository users;
    @Autowired EntityManager entities;
    @Autowired JdbcTemplate jdbc;
    @Autowired DeleteSelectedCleanupAccount deletion;
    @Autowired CleanupSelectionRepository selections;
    @Autowired PlatformTransactionManager transactions;

    @Test
    void requiresAdminRoleAndViewPermission() throws Exception {
        String path = BASE + UUID.randomUUID();
        mvc.perform(get(path)).andExpect(status().isUnauthorized());
        mvc.perform(get(path).header("Authorization", token(Role.ADMIN, Set.of())))
                .andExpect(status().isForbidden());
        mvc.perform(get(path).header("Authorization",
                        token(Role.ADMIN, Set.of("MANAGE_REGISTRATION_SECURITY"))))
                .andExpect(status().isForbidden());
        mvc.perform(get(path).header("Authorization", token(Role.CUSTOMER, Set.of(VIEW))))
                .andExpect(status().isForbidden());
    }

    @ParameterizedTest
    @EnumSource(UserState.class)
    void exposesCurrentStateWithoutCredentialsOrContactData(UserState state) throws Exception {
        User user = users.save(User.registerWithEmail(
                com.example.demo.iam.internal.domain.user.Email.of(
                        new Email("state-" + UUID.randomUUID() + "@example.com")),
                com.example.demo.iam.internal.domain.user.UserName.of(new UserName("Test", "Account")),
                "test-password-hash"));
        entities.flush();
        jdbc.update("update users set state = ? where id = ?", state.name(), user.id());

        mvc.perform(get(BASE + user.id()).header("Authorization", token(Role.ADMIN, Set.of(VIEW))))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.id").value(user.id().toString()))
                .andExpect(jsonPath("$.state").value(state.name()))
                .andExpect(jsonPath("$.signupSource").value("EMAIL"))
                .andExpect(jsonPath("$.*", hasSize(3)));
    }

    @Test
    void returnsNotFoundForAnUnknownAccount() throws Exception {
        mvc.perform(get(BASE + UUID.randomUUID())
                        .header("Authorization", token(Role.ADMIN, Set.of(VIEW))))
                .andExpect(status().isNotFound());
    }

    @Test
    void aLifecycleRowWithoutARemovalMarkerDoesNotClaimAnAccountWasRemoved() throws Exception {
        UUID id = UUID.randomUUID();
        jdbc.update("insert into iam_account_lifecycle (account_id) values (?)", id);
        mvc.perform(get(BASE + id).header("Authorization", token(Role.ADMIN, Set.of(VIEW))))
                .andExpect(status().isNotFound());
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void exposesCleanupRemovalAndEvidenceEvenAfterTheSelectionIsDiscarded() throws Exception {
        UUID id = UUID.randomUUID();
        UUID selection = UUID.randomUUID();
        UUID actor = UUID.randomUUID();
        UUID attempt = UUID.randomUUID();
        var tx = new TransactionTemplate(transactions);
        try {
            tx.executeWithoutResult(status -> {
                jdbc.update("""
                        insert into users (id, email, first_name, failed_logins, role, signup_source, state, version)
                        values (?, ?, 'Removal status test', 0, 'CUSTOMER', 'EMAIL', 'PENDING_VERIFICATION', 0)
                        """, id, id + "@example.invalid");
                jdbc.update("""
                        insert into customer_profiles (user_id, created_at, version)
                        values (?, current_timestamp - interval '48 hours', 0)
                        """, id);
                jdbc.update("""
                        insert into registration_attempts
                            (id, occurred_at, duration_ms, http_status, outcome, user_id, verification_required)
                        values (?, current_timestamp, 1, 201, 'CREATED', ?, true)
                        """, attempt, id);
                jdbc.update("""
                        insert into registration_attempt_details
                            (attempt_id, capture_id, captured_at, user_agent, accept_language)
                        values (?, ?, current_timestamp, 'removal-status-test', 'en')
                        """, attempt, UUID.randomUUID());
                var now = Instant.now().truncatedTo(ChronoUnit.MICROS);
                selections.create(selection, actor, new CleanupWindow(now, 168, 24), now, List.of(id));
                selections.markConfirmed(selection, actor, now);
            });
            deletion.delete(actor, selection, id);
            jdbc.update("delete from customer_cleanup_selections where id = ?", selection);

            String auth = token(Role.ADMIN, Set.of(VIEW));
            mvc.perform(get(BASE + id).header("Authorization", auth))
                    .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
                    .andExpect(jsonPath("$.id").value(id.toString()))
                    .andExpect(jsonPath("$.state").value("REMOVED"))
                    .andExpect(jsonPath("$.signupSource").isEmpty())
                    .andExpect(jsonPath("$.email").doesNotExist())
                    .andExpect(jsonPath("$.firstName").doesNotExist());
            mvc.perform(get("/api/admin/registration-security/attempts").header("Authorization", auth))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.items[?(@.id=='" + attempt + "')].userId").value(id.toString()));
            mvc.perform(get("/api/admin/registration-security/attempts/" + attempt + "/details")
                            .header("Authorization", auth))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.details.userAgent").value("removal-status-test"));
        } finally {
            tx.executeWithoutResult(status -> {
                jdbc.update("delete from registration_attempts where id = ?", attempt);
                jdbc.update("delete from audit_entries where actor_id = ?", actor);
                jdbc.update("delete from customer_cleanup_selections where id = ?", selection);
                jdbc.update("delete from customer_profiles where user_id = ?", id);
                jdbc.update("delete from users where id = ?", id);
                jdbc.update("delete from iam_account_lifecycle where account_id = ?", id);
            });
        }
    }

    private String token(Role role, Set<String> permissions) {
        return "Bearer " + tokens.issue(new AuthenticatedUser(UUID.randomUUID(),
                new Email("account-viewer@example.com"), "Account viewer", role, null, false), permissions);
    }

    @Test
    void detailsAndBatchRequireTheExistingViewPermission() throws Exception {
        for (String path : List.of(BASE + UUID.randomUUID() + "/details",
                BASE.substring(0, BASE.length() - 1) + "?ids=" + UUID.randomUUID())) {
            mvc.perform(get(path)).andExpect(status().isUnauthorized());
            mvc.perform(get(path).header("Authorization", token(Role.ADMIN, Set.of())))
                    .andExpect(status().isForbidden());
            mvc.perform(get(path).header("Authorization", token(Role.CUSTOMER, Set.of(VIEW))))
                    .andExpect(status().isForbidden());
        }
    }

    @Test
    void detailsExposeSafeCredentialMetadataAndPreciseSecurityTimes() throws Exception {
        var user = users.save(User.registerWithEmail(
                com.example.demo.iam.internal.domain.user.Email.of(new Email(UUID.randomUUID() + "@example.invalid")),
                com.example.demo.iam.internal.domain.user.UserName.of(new UserName("Test", "Metadata")), "never-expose-this-hash"));
        entities.flush();
        jdbc.update("update users set failed_logins = 3, locked_until = '2026-09-17T12:34:56Z', pending_email = 'pending@example.invalid' where id = ?", user.id());
        jdbc.update("""
                insert into user_credentials (id, user_id, signup_source, provider_user_id, provider_email, provider_name, linked_at)
                values (?, ?, 'GOOGLE', ?, 'provider@example.invalid', 'Provider Name', '2026-09-01T10:20:30Z')
                """, UUID.randomUUID(), user.id(), UUID.randomUUID().toString());
        var response = mvc.perform(get(BASE + user.id() + "/details")
                        .header("Authorization", token(Role.ADMIN, Set.of(VIEW))))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.role").value("CUSTOMER"))
                .andExpect(jsonPath("$.failedLogins").value(3))
                .andExpect(jsonPath("$.lockedUntil").value("2026-09-17T12:34:56Z"))
                .andExpect(jsonPath("$.pendingEmail").value("pending@example.invalid"))
                .andExpect(jsonPath("$.credentials", hasSize(2)))
                .andExpect(jsonPath("$.credentials[0].passwordConfigured").value(true))
                .andExpect(jsonPath("$.credentials[1].linkedAt").value("2026-09-01T10:20:30Z"))
                .andReturn().getResponse().getContentAsString();
        org.assertj.core.api.Assertions.assertThat(response).doesNotContain("never-expose-this-hash", "passwordHash", "tokenHash");
        mvc.perform(get(BASE.substring(0, BASE.length() - 1)).param("ids", user.id().toString())
                        .header("Authorization", token(Role.ADMIN, Set.of(VIEW))))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$[0].state").value("PENDING_VERIFICATION"))
                .andExpect(jsonPath("$[0].*", hasSize(3)));
    }

    @Test
    void batchIsBoundedAndRemovedDetailsContainNoCredentials() throws Exception {
        String auth = token(Role.ADMIN, Set.of(VIEW));
        String ids = java.util.stream.IntStream.range(0, 101).mapToObj(i -> UUID.randomUUID().toString())
                .collect(java.util.stream.Collectors.joining(","));
        mvc.perform(get(BASE.substring(0, BASE.length() - 1)).param("ids", ids).header("Authorization", auth))
                .andExpect(status().isBadRequest());
        UUID removed = UUID.randomUUID();
        jdbc.update("insert into iam_account_lifecycle (account_id, removed_at) values (?, current_timestamp)", removed);
        mvc.perform(get(BASE + removed + "/details").header("Authorization", auth))
                .andExpect(status().isOk()).andExpect(jsonPath("$.state").value("REMOVED"))
                .andExpect(jsonPath("$.email").isEmpty()).andExpect(jsonPath("$.credentials", hasSize(0)))
                .andExpect(jsonPath("$.removedAt").isNotEmpty());
        mvc.perform(get(BASE + UUID.randomUUID() + "/details").header("Authorization", auth))
                .andExpect(status().isNotFound());
    }

    @Test
    void missingLegacyStateIsNotReportedAsPermanentRemoval() throws Exception {
        var user = users.save(User.registerWithEmail(
                com.example.demo.iam.internal.domain.user.Email.of(new Email(UUID.randomUUID() + "@example.invalid")),
                com.example.demo.iam.internal.domain.user.UserName.of(new UserName("Legacy", "State")), "hash"));
        entities.flush();
        jdbc.update("update users set state = null, signup_source = null where id = ?", user.id());
        String auth = token(Role.ADMIN, Set.of(VIEW));
        for (String suffix : List.of("", "/details")) {
            mvc.perform(get(BASE + user.id() + suffix).header("Authorization", auth))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.state").value("UNKNOWN"));
        }
        mvc.perform(get(BASE.substring(0, BASE.length() - 1)).param("ids", user.id().toString()).header("Authorization", auth))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].state").value("UNKNOWN"));
    }
}
