package com.example.demo.currency;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.demo.iam.AuthenticatedUser;
import com.example.demo.iam.Role;
import com.example.demo.security.TokenService;
import com.example.demo.shared.inputs.Email;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Verifies {@code /api/admin/currencies} is gated to admins: an admin token reaches the read endpoint
 * (200), a customer token is rejected by the {@code /api/admin/**} rule (403).
 */
@SpringBootTest
@AutoConfigureMockMvc
class CurrencyAdminControllerTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    TokenService tokenService;

    private String tokenFor(Role role) {
        return tokenService.issue(new AuthenticatedUser(
                UUID.randomUUID(), new Email("user@example.com"), "User", role, null, false));
    }

    @Test
    void adminCanListRegisteredCurrencies() throws Exception {
        mockMvc.perform(get("/api/admin/currencies").header("Authorization", "Bearer " + tokenFor(Role.ADMIN)))
                .andExpect(status().isOk());
    }

    @Test
    void aCustomerIsForbidden() throws Exception {
        mockMvc.perform(get("/api/admin/currencies").header("Authorization", "Bearer " + tokenFor(Role.CUSTOMER)))
                .andExpect(status().isForbidden());
    }
}
