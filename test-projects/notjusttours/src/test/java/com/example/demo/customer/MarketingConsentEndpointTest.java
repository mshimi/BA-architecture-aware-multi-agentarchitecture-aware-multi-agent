package com.example.demo.customer;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.demo.customer.internal.domain.profile.CustomerProfile;
import com.example.demo.customer.internal.domain.profile.CustomerProfileRepository;
import com.example.demo.iam.AuthenticatedUser;
import com.example.demo.iam.Role;
import com.example.demo.iam.SignupSource;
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

/**
 * {@code PUT /api/customer/profile/marketing-consent} — the act the consent record evidences. Grant stamps a
 * fresh PROFILE_SETTINGS record, withdraw ends it (and with it every marketing category), and the profile GET
 * reflects both — which is what unlocks the storefront's communications panel.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class MarketingConsentEndpointTest {

    private static final String CONSENT = "/api/customer/profile/marketing-consent";
    private static final String PROFILE = "/api/customer/profile";

    private final UUID customer = UUID.randomUUID();

    @Autowired
    MockMvc mockMvc;

    @Autowired
    TokenService tokenService;

    @Autowired
    CustomerProfileRepository profiles;

    private <B extends AbstractMockHttpServletRequestBuilder<B>> B asCustomer(B builder) {
        return builder.header("Authorization", "Bearer " + tokenService.issue(new AuthenticatedUser(
                        customer, new Email("c@example.com"), "C", Role.CUSTOMER, null, false)))
                .cookie(new Cookie("XSRF-TOKEN", "t")).header("X-XSRF-TOKEN", "t");
    }

    private void seed() {
        CustomerProfile profile = CustomerProfile.createFor(customer);
        profile.recordAccountDetails("ada@example.com", "Ada", "Lovelace", SignupSource.EMAIL);
        profiles.save(profile);
    }

    private void setConsent(boolean granted) throws Exception {
        mockMvc.perform(asCustomer(put(CONSENT)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"granted\":" + granted + "}"))
                .andExpect(status().isNoContent());
    }

    @Test
    void grantingRecordsAStandingProfileSettingsConsent() throws Exception {
        seed();

        setConsent(true);

        mockMvc.perform(asCustomer(get(PROFILE)))
                .andExpect(jsonPath("$.communications.marketing.granted").value(true))
                .andExpect(jsonPath("$.communications.marketing.source").value("PROFILE_SETTINGS"))
                .andExpect(jsonPath("$.communications.marketing.givenAt").exists());
    }

    @Test
    void withdrawingEndsTheConsent() throws Exception {
        seed();
        setConsent(true);

        setConsent(false);

        mockMvc.perform(asCustomer(get(PROFILE)))
                .andExpect(jsonPath("$.communications.marketing.granted").value(false))
                .andExpect(jsonPath("$.communications.marketing.withdrawnAt").exists());
    }

    @Test
    void withdrawingANeverGivenConsentIsANoOp() throws Exception {
        seed();

        setConsent(false);

        mockMvc.perform(asCustomer(get(PROFILE)))
                .andExpect(jsonPath("$.communications.marketing.granted").value(false));
    }

    @Test
    void aMissingBodyFieldIsRefused() throws Exception {
        seed();

        mockMvc.perform(asCustomer(put(CONSENT)).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
    }
}
