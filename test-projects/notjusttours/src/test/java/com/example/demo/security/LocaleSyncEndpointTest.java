package com.example.demo.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.demo.customer.LocalePreferenceChanged;
import com.example.demo.iam.AuthenticatedUser;
import com.example.demo.iam.Role;
import com.example.demo.shared.inputs.Email;
import jakarta.servlet.http.Cookie;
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
 * {@code PUT /api/me/locale} — the storefront's cookie-driven locale sync: a customer's call publishes
 * {@link LocalePreferenceChanged} (the pipeline's long-missing producer), anyone else's is a silent no-op.
 * The currency value itself comes from the validated resolver, so the event never carries a raw cookie.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@RecordApplicationEvents
class LocaleSyncEndpointTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    TokenService tokenService;

    @Autowired
    ApplicationEvents events;

    private <B extends AbstractMockHttpServletRequestBuilder<B>> B as(B builder, UUID id, Role role) {
        return builder.header("Authorization", "Bearer " + tokenService.issue(new AuthenticatedUser(
                        id, new Email("locale@example.com"), "L", role, null, false)))
                .cookie(new Cookie("XSRF-TOKEN", "t")).header("X-XSRF-TOKEN", "t");
    }

    @Test
    void aCustomersSyncPublishesTheLocaleEvent() throws Exception {
        UUID customerId = UUID.randomUUID();

        mockMvc.perform(as(put("/api/me/locale"), customerId, Role.CUSTOMER)
                        .cookie(new Cookie("currency", "EUR")))
                .andExpect(status().isNoContent());

        assertThat(events.stream(LocalePreferenceChanged.class))
                .singleElement()
                .satisfies(event -> {
                    assertThat(event.userId()).isEqualTo(customerId);
                    assertThat(event.currency()).isNotNull(); // resolver-validated, never a raw cookie echo
                });
    }

    @Test
    void anAdminsCallIsASilentNoOp() throws Exception {
        mockMvc.perform(as(put("/api/me/locale"), UUID.randomUUID(), Role.ADMIN)
                        .cookie(new Cookie("currency", "EUR")))
                .andExpect(status().isNoContent());

        assertThat(events.stream(LocalePreferenceChanged.class)).isEmpty();
    }
}
