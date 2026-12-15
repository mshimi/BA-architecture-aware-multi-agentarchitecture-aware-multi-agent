package com.example.demo.adminnotification;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.demo.iam.AuthenticatedUser;
import com.example.demo.iam.Role;
import com.example.demo.adminnotification.application.RegisterAdminNotificationUseCase;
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
 * The admin notification centre end to end: a broadcast reaches every following admin (default = follow all), an
 * admin's own reply is excluded from their own feed but seen by other admins, read state is per-admin, unfollowing a
 * kind hides it, and the surface is admin-only.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AdminNotificationIntegrationTest {

    private final UUID adminA = UUID.randomUUID();
    private final UUID adminB = UUID.randomUUID();

    @Autowired
    MockMvc mockMvc;

    @Autowired
    TokenService tokenService;

    @Autowired
    RegisterAdminNotificationUseCase register;

    private String token(UUID id, Role role) {
        return "Bearer " + tokenService.issue(new AuthenticatedUser(
                id, new Email("u@example.com"), "U", role, null, false));
    }

    private <B extends AbstractMockHttpServletRequestBuilder<B>> B as(B builder, UUID adminId) {
        return builder.header("Authorization", token(adminId, Role.ADMIN))
                .cookie(new Cookie("XSRF-TOKEN", "t")).header("X-XSRF-TOKEN", "t");
    }

    @Test
    void aCustomerMessageReachesFollowingAdminsAndReadIsPerAdmin() throws Exception {
        register.supportNewMessage(UUID.randomUUID(), "my payment failed", false, null);

        // adminA has no saved prefs → follows all → sees it, unread.
        mockMvc.perform(get("/api/admin/notifications").header("Authorization", token(adminA, Role.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].type").value("SUPPORT_NEW_MESSAGE"))
                .andExpect(jsonPath("$[0].payload.fromAdmin").value(false))
                .andExpect(jsonPath("$[0].read").value(false));
        mockMvc.perform(get("/api/admin/notifications/unread/count").header("Authorization", token(adminA, Role.ADMIN)))
                .andExpect(status().isOk()).andExpect(jsonPath("$").value(1));

        // Mark all read for adminA → count drops; adminB is unaffected (per-admin receipts).
        mockMvc.perform(as(post("/api/admin/notifications/read-all"), adminA)).andExpect(status().isNoContent());
        mockMvc.perform(get("/api/admin/notifications/unread/count").header("Authorization", token(adminA, Role.ADMIN)))
                .andExpect(status().isOk()).andExpect(jsonPath("$").value(0));
        mockMvc.perform(get("/api/admin/notifications/unread/count").header("Authorization", token(adminB, Role.ADMIN)))
                .andExpect(status().isOk()).andExpect(jsonPath("$").value(1));
    }

    @Test
    void anAdminReplyNotifiesOtherAdminsButNotTheReplier() throws Exception {
        register.supportNewMessage(UUID.randomUUID(), "looking into it", true, adminA);

        // adminA raised it → excluded from their own feed.
        mockMvc.perform(get("/api/admin/notifications").header("Authorization", token(adminA, Role.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        // adminB is not the actor → sees the colleague's reply.
        mockMvc.perform(get("/api/admin/notifications").header("Authorization", token(adminB, Role.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].payload.fromAdmin").value(true));
    }

    @Test
    void unfollowingAKindHidesItAndDefaultsShowAllTypes() throws Exception {
        register.supportNewMessage(UUID.randomUUID(), "hello", false, null);

        // Default subscriptions: every kind followed.
        mockMvc.perform(get("/api/admin/notifications/subscriptions").header("Authorization", token(adminB, Role.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.events[?(@.code=='SUPPORT_NEW_MESSAGE')].following").value(true))
                .andExpect(jsonPath("$.events[?(@.code=='SUPPORT_NEW_TICKET')].following").value(true));

        // Unfollow SUPPORT_NEW_MESSAGE → it no longer appears, and the setting reflects it.
        mockMvc.perform(as(delete("/api/admin/notifications/subscriptions/SUPPORT_NEW_MESSAGE"), adminB))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/admin/notifications").header("Authorization", token(adminB, Role.ADMIN)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        mockMvc.perform(get("/api/admin/notifications/subscriptions").header("Authorization", token(adminB, Role.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.events[?(@.code=='SUPPORT_NEW_MESSAGE')].following").value(false))
                .andExpect(jsonPath("$.events[?(@.code=='SUPPORT_NEW_TICKET')].following").value(true));

        // Re-follow restores it.
        mockMvc.perform(as(put("/api/admin/notifications/subscriptions/SUPPORT_NEW_MESSAGE"), adminB))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/admin/notifications").header("Authorization", token(adminB, Role.ADMIN)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void theSurfaceIsAdminOnly() throws Exception {
        mockMvc.perform(get("/api/admin/notifications").header("Authorization", token(UUID.randomUUID(), Role.CUSTOMER)))
                .andExpect(status().isForbidden());
    }
}
