package com.example.demo.support;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.demo.iam.AuthenticatedUser;
import com.example.demo.iam.Role;
import com.example.demo.security.TokenService;
import com.example.demo.shared.inputs.Email;
import jakarta.servlet.http.Cookie;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

/**
 * The customer support chat end to end: a first post opens the (one) ticket, a second post appends to the same
 * ticket (the singleton invariant), the chat read reflects the thread, and the surface is customer-gated. Posts are
 * multipart (body + optional files).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class SupportCustomerChatIntegrationTest {

    private static final UUID CUSTOMER = UUID.randomUUID();

    @Autowired
    MockMvc mockMvc;

    @Autowired
    TokenService tokenService;

    private String tokenFor(UUID id, Role role) {
        return "Bearer " + tokenService.issue(new AuthenticatedUser(
                id, new Email("c@example.com"), "Cara", role, null, false));
    }

    private <B extends AbstractMockHttpServletRequestBuilder<B>> B customer(B builder) {
        return builder.header("Authorization", tokenFor(CUSTOMER, Role.CUSTOMER))
                .cookie(new Cookie("XSRF-TOKEN", "t")).header("X-XSRF-TOKEN", "t");
    }

    @Test
    void firstPostOpensTheTicketAndTheSecondAppends() throws Exception {
        mockMvc.perform(customer(multipart("/api/customer/support/messages")).param("body", "My payment failed"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasOpenTicket").value(true))
                .andExpect(jsonPath("$.waitingState").value("WAITING_ADMIN"))
                .andExpect(jsonPath("$.messages.length()").value(1))
                .andExpect(jsonPath("$.messages[0].body").value("My payment failed"))
                .andExpect(jsonPath("$.messages[0].fromAdmin").value(false));

        mockMvc.perform(customer(multipart("/api/customer/support/messages")).param("body", "still stuck"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.messages.length()").value(2)); // same ticket, appended

        mockMvc.perform(get("/api/customer/support").header("Authorization", tokenFor(CUSTOMER, Role.CUSTOMER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasOpenTicket").value(true))
                .andExpect(jsonPath("$.messages.length()").value(2));
    }

    @Test
    void theStatusEndpointDrivesTheBadge() throws Exception {
        // No ticket yet → nothing pending.
        mockMvc.perform(get("/api/customer/support/status").header("Authorization", tokenFor(CUSTOMER, Role.CUSTOMER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasOpenTicket").value(false));

        // After a customer post it is support's turn, not the customer's (no badge).
        mockMvc.perform(customer(multipart("/api/customer/support/messages")).param("body", "help please"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/customer/support/status").header("Authorization", tokenFor(CUSTOMER, Role.CUSTOMER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasOpenTicket").value(true))
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(jsonPath("$.waitingState").value("WAITING_ADMIN"));
    }

    @Test
    void theStatusEndpointIsCustomerOnly() throws Exception {
        mockMvc.perform(get("/api/customer/support/status")
                        .header("Authorization", tokenFor(UUID.randomUUID(), Role.ADMIN)))
                .andExpect(status().isForbidden());
    }

    @Test
    void anEmptyMessageIsRejected() throws Exception {
        mockMvc.perform(customer(multipart("/api/customer/support/messages")).param("body", "   "))
                .andExpect(status().isBadRequest());
    }

    @Test
    void aCustomerWithNoTicketSeesAnEmptyChat() throws Exception {
        mockMvc.perform(get("/api/customer/support")
                        .header("Authorization", tokenFor(UUID.randomUUID(), Role.CUSTOMER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasOpenTicket").value(false));
    }

    @Test
    void theSurfaceIsCustomerOnly() throws Exception {
        mockMvc.perform(get("/api/customer/support")
                        .header("Authorization", tokenFor(UUID.randomUUID(), Role.ADMIN)))
                .andExpect(status().isForbidden());
    }
}
