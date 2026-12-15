package com.example.demo.customer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.demo.iam.AuthenticateUserUseCase;
import com.example.demo.iam.AuthenticatedUser;
import com.example.demo.iam.Role;
import com.example.demo.security.TokenService;
import com.example.demo.shared.inputs.Email;
import com.example.demo.shared.inputs.UserName;
import com.example.demo.shared.inputs.UserPassword;
import jakarta.servlet.http.Cookie;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/**
 * {@code DELETE /api/customer/account} end to end: a 204 leaves the iam row tombstoned (state DELETED, the
 * address freed for re-registration), and a repeat call answers 409 — DELETED is terminal.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AccountDeletionEndpointTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    TokenService tokenService;

    @Autowired
    AuthenticateUserUseCase authenticate;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    jakarta.persistence.EntityManager em;

    @Test
    void deletingTheAccountTombstonesTheUserAndARepeatIsAConflict() throws Exception {
        String email = "erase-me-" + UUID.randomUUID() + "@example.com";
        UUID userId = authenticate.execute(new AuthenticateUserUseCase.RegisterWithEmail(
                        UserName.of("Erase", "Me"), new Email(email), new UserPassword("Password1")))
                .getSuccess().orElseThrow().userId();
        String bearer = "Bearer " + tokenService.issue(new AuthenticatedUser(
                userId, new Email(email), "Erase", Role.CUSTOMER, null, false));

        mockMvc.perform(delete("/api/customer/account")
                        .header("Authorization", bearer)
                        .cookie(new Cookie("XSRF-TOKEN", "t")).header("X-XSRF-TOKEN", "t"))
                .andExpect(status().isNoContent());
        em.flush(); // send the pending UPDATEs so the raw-JDBC assertions read what the tx wrote

        assertThat(jdbc.queryForObject("select state from users where id = ?", String.class, userId))
                .isEqualTo("DELETED");
        assertThat(jdbc.queryForObject("select count(*) from users where email = ?", Integer.class, email))
                .isZero(); // the original address is free again

        // The row still exists but DELETED is terminal — the repeat maps to the controller's 409.
        mockMvc.perform(delete("/api/customer/account")
                        .header("Authorization", bearer)
                        .cookie(new Cookie("XSRF-TOKEN", "t")).header("X-XSRF-TOKEN", "t"))
                .andExpect(status().isConflict());
    }
}
