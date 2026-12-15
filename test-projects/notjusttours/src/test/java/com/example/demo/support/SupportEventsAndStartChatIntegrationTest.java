package com.example.demo.support;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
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
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

/**
 * The support domain events are published (what {@code notification} consumes), and an admin can start a chat with a
 * customer (admin-initiated → the customer's turn, assigned to the admin).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@RecordApplicationEvents
class SupportEventsAndStartChatIntegrationTest {

    private static final UUID CUSTOMER = UUID.randomUUID();

    @Autowired
    MockMvc mockMvc;

    @Autowired
    TokenService tokenService;

    @Autowired
    ApplicationEvents events;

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

    @Test
    void theConversationPublishesSupportEvents() throws Exception {
        String opened = mockMvc.perform(multipart("/api/customer/support/messages")
                        .param("body", "My booking is wrong")
                        .header("Authorization", customerToken())
                        .cookie(new Cookie("XSRF-TOKEN", "t")).header("X-XSRF-TOKEN", "t"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        UUID ticketId = UUID.fromString(JsonPath.read(opened, "$.ticketId"));

        mockMvc.perform(admin(multipart("/api/admin/support/" + ticketId + "/reply")).param("body", "Looking into it"))
                .andExpect(status().isOk());

        assertThat(events.stream(SupportEvent.TicketOpened.class)).hasSize(1);
        assertThat(events.stream(SupportEvent.CustomerMessagePosted.class)).hasSize(1);
        assertThat(events.stream(SupportEvent.AdminReplied.class))
                .singleElement()
                .satisfies(reply -> assertThat(reply.customerEmail()).isEqualTo("c@example.com"));
    }

    @Test
    void adminStartsAChatWithACustomer() throws Exception {
        UUID target = UUID.randomUUID();

        mockMvc.perform(admin(multipart("/api/admin/support/start-chat"))
                        .param("targetUserId", target.toString())
                        .param("targetEmail", "target@example.com")
                        .param("targetName", "Tariq")
                        .param("body", "Hi, following up on your enquiry"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.header.status").value("OPEN"))
                .andExpect(jsonPath("$.header.waitingState").value("WAITING_CLIENT"))
                .andExpect(jsonPath("$.header.customerEmail").value("target@example.com"))
                .andExpect(jsonPath("$.header.assignedAdminId").isNotEmpty())
                .andExpect(jsonPath("$.messages.length()").value(1))
                .andExpect(jsonPath("$.messages[0].fromAdmin").value(true));
    }
}
