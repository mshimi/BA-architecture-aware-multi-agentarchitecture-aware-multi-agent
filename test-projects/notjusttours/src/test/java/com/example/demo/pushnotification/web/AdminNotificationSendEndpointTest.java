package com.example.demo.pushnotification.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.demo.iam.AuthenticatedUser;
import com.example.demo.iam.Role;
import com.example.demo.pushnotification.domain.CustomerNotificationRepository;
import com.example.demo.pushnotification.domain.NotificationType;
import com.example.demo.pushnotification.domain.PromotionPayload;
import com.example.demo.security.TokenService;
import com.example.demo.shared.inputs.Email;
import jakarta.servlet.http.Cookie;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

/** The admin hand-send: a promotion lands as the recipient's unread notification; junk is refused. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AdminNotificationSendEndpointTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    TokenService tokenService;

    @Autowired
    CustomerNotificationRepository notifications;

    private <B extends AbstractMockHttpServletRequestBuilder<B>> B asAdmin(B builder) {
        return builder.header("Authorization", "Bearer " + tokenService.issue(new AuthenticatedUser(
                        UUID.randomUUID(), new Email("a@example.com"), "A", Role.ADMIN, null, false)))
                .cookie(new Cookie("XSRF-TOKEN", "t")).header("X-XSRF-TOKEN", "t");
    }

    @Test
    void aHandSentPromotionLandsOnTheRecipient() throws Exception {
        UUID recipient = UUID.randomUUID();

        mockMvc.perform(asAdmin(post("/api/admin/customer-notifications/promotion"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"recipientId\":\"" + recipient
                                + "\",\"headline\":\"Weekend deal: -15% on diving\",\"promoCode\":\"DIVE15\"}"))
                .andExpect(status().isNoContent());

        assertThat(notifications.findUnreadForRecipient(recipient, 0, 10))
                .singleElement()
                .satisfies(notification -> {
                    assertThat(notification.type()).isEqualTo(NotificationType.PROMOTION);
                    PromotionPayload payload = (PromotionPayload) notification.payload();
                    assertThat(payload.headline()).isEqualTo("Weekend deal: -15% on diving");
                    assertThat(payload.promoCode()).isEqualTo("DIVE15");
                });
    }

    @Test
    void aBlankHeadlineIsRefused() throws Exception {
        mockMvc.perform(asAdmin(post("/api/admin/customer-notifications/promotion"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"recipientId\":\"" + UUID.randomUUID() + "\",\"headline\":\"  \"}"))
                .andExpect(status().isBadRequest());
    }
}
