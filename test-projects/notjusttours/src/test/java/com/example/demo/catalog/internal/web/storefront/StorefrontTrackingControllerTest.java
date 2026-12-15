package com.example.demo.catalog.internal.web.storefront;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.demo.analytics.AnalyticsEvent;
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
import org.springframework.http.MediaType;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/**
 * The storefront tracking beacon: a customer's excursion-view POST returns 202 and publishes an
 * {@link AnalyticsEvent.ExcursionViewed} carrying the excursion, the resolved visitor identity/type, and the
 * client-supplied language/device — for the event-only analytics module to record.
 */
@SpringBootTest
@AutoConfigureMockMvc
@RecordApplicationEvents
@Transactional
class StorefrontTrackingControllerTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    TokenService tokenService;

    @Autowired
    ApplicationEvents applicationEvents;

    @Test
    void beaconPublishesAnExcursionViewedEvent() throws Exception {
        UUID customer = UUID.randomUUID();
        UUID excursion = UUID.randomUUID();
        String token = "Bearer " + tokenService.issue(new AuthenticatedUser(
                customer, new Email("v@example.com"), "Vi", Role.CUSTOMER, null, false));

        mockMvc.perform(post("/api/track/excursion-view")
                        .header("Authorization", token)
                        .cookie(new Cookie("XSRF-TOKEN", "t")).header("X-XSRF-TOKEN", "t")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"excursionId\":\"" + excursion + "\",\"language\":\"en\",\"device\":\"MOBILE\"}"))
                .andExpect(status().isAccepted());

        assertThat(applicationEvents.stream(AnalyticsEvent.ExcursionViewed.class).toList())
                .singleElement()
                .satisfies(event -> {
                    assertThat(event.excursionId()).isEqualTo(excursion);
                    assertThat(event.userId()).isEqualTo(customer);
                    assertThat(event.visitorType()).isEqualTo(AnalyticsEvent.VisitorType.CUSTOMER);
                    assertThat(event.language()).isEqualTo("en");
                    assertThat(event.device()).isEqualTo(AnalyticsEvent.DeviceType.MOBILE);
                });
    }
}
