package com.example.demo.support;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.demo.iam.AuthenticatedUser;
import com.example.demo.iam.Role;
import com.example.demo.security.TokenService;
import com.example.demo.shared.inputs.Email;
import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.http.Cookie;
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
 * The staff support surface end to end: the inbox and detail reads, a reply / private note / metadata edit (with its
 * audit entry) / close, closure being terminal, and admin-only gating.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class SupportAdminIntegrationTest {

    private static final UUID CUSTOMER = UUID.randomUUID();

    @Autowired
    MockMvc mockMvc;

    @Autowired
    TokenService tokenService;

    @Autowired
    org.springframework.jdbc.core.JdbcTemplate jdbc;

    /**
     * The inbox and stats assertions count ABSOLUTE rows, but the Testcontainers database is reused across
     * runs — a ticket some older (or crashed) test committed lingers forever and shifts every count. Start
     * from the empty inbox these tests assume; the wipe rolls back with the test transaction.
     */
    @org.junit.jupiter.api.BeforeEach
    void startFromAnEmptyInbox() {
        jdbc.update("delete from support_ticket_message_attachments");
        jdbc.update("delete from support_ticket_messages");
        jdbc.update("delete from support_ticket_audit_entries");
        jdbc.update("delete from support_tickets");
    }

    private String customerToken() {
        return "Bearer " + tokenService.issue(new AuthenticatedUser(
                CUSTOMER, new Email("c@example.com"), "Cara", Role.CUSTOMER, null, false));
    }

    private String adminToken() {
        return "Bearer " + tokenService.issue(new AuthenticatedUser(
                UUID.randomUUID(), new Email("a@example.com"), "Ada", Role.ADMIN, null, false));
    }

    private <B extends AbstractMockHttpServletRequestBuilder<B>> B admin(B builder) {
        return builder.header("Authorization", adminToken())
                .cookie(new Cookie("XSRF-TOKEN", "t")).header("X-XSRF-TOKEN", "t");
    }

    private UUID seedTicket() throws Exception {
        String response = mockMvc.perform(multipart("/api/customer/support/messages")
                        .param("body", "My booking is wrong")
                        .header("Authorization", customerToken())
                        .cookie(new Cookie("XSRF-TOKEN", "t")).header("X-XSRF-TOKEN", "t"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return UUID.fromString(JsonPath.read(response, "$.ticketId"));
    }

    @Test
    void adminSeesTheInboxAndTheDetail() throws Exception {
        UUID ticketId = seedTicket();

        mockMvc.perform(get("/api/admin/support").header("Authorization", adminToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rows.length()").value(1))
                .andExpect(jsonPath("$.rows[0].header.status").value("OPEN"))
                .andExpect(jsonPath("$.rows[0].header.waitingState").value("WAITING_ADMIN"))
                .andExpect(jsonPath("$.rows[0].lastMessage.excerpt").value("My booking is wrong"))
                .andExpect(jsonPath("$.rows[0].lastMessage.fromAdmin").value(false));

        mockMvc.perform(get("/api/admin/support/" + ticketId).header("Authorization", adminToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.header.subject").value("My booking is wrong"))
                .andExpect(jsonPath("$.messages.length()").value(1));
    }

    @Test
    void replyNoteAndMetadataFlowThroughToTheDetail() throws Exception {
        UUID ticketId = seedTicket();

        mockMvc.perform(admin(multipart("/api/admin/support/" + ticketId + "/reply")).param("body", "Looking into it"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.header.waitingState").value("WAITING_CLIENT"))
                .andExpect(jsonPath("$.messages.length()").value(2))
                .andExpect(jsonPath("$.messages[1].fromAdmin").value(true));

        mockMvc.perform(admin(multipart("/api/admin/support/" + ticketId + "/notes"))
                        .param("body", "internal: dupe charge"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.messages.length()").value(3)); // detail includes the note

        mockMvc.perform(admin(patch("/api/admin/support/" + ticketId + "/priority"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"priority\":\"HIGH\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.header.priority").value("HIGH"))
                .andExpect(jsonPath("$.audit.length()").value(1))
                .andExpect(jsonPath("$.audit[0].type").value("PRIORITY_CHANGED"))
                .andExpect(jsonPath("$.audit[0].toValue").value("HIGH"));
    }

    @Test
    void theStatsEndpointCountsTheOpenBacklogAndReflectsAReply() throws Exception {
        UUID ticketId = seedTicket();

        // One open ticket, awaiting the admin.
        mockMvc.perform(get("/api/admin/support/stats").header("Authorization", adminToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.open").value(1))
                .andExpect(jsonPath("$.awaitingAdmin").value(1));

        // After the admin replies it is the customer's turn — still open, no longer awaiting admin.
        mockMvc.perform(admin(multipart("/api/admin/support/" + ticketId + "/reply")).param("body", "on it"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/admin/support/stats").header("Authorization", adminToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.open").value(1))
                .andExpect(jsonPath("$.awaitingAdmin").value(0));
    }

    @Test
    void closeIsTerminal() throws Exception {
        UUID ticketId = seedTicket();

        mockMvc.perform(admin(post("/api/admin/support/" + ticketId + "/close")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.header.status").value("CLOSED"));

        mockMvc.perform(admin(multipart("/api/admin/support/" + ticketId + "/reply")).param("body", "too late"))
                .andExpect(status().isConflict());
    }

    @Test
    void theAdminSurfaceIsAdminOnly() throws Exception {
        mockMvc.perform(get("/api/admin/support").header("Authorization", customerToken()))
                .andExpect(status().isForbidden());
    }
}
