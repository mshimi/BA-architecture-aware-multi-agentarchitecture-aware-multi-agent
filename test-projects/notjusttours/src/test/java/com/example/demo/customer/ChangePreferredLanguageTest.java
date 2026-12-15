package com.example.demo.customer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.demo.customer.internal.application.ChangePreferredLanguageUseCase;
import com.example.demo.customer.internal.domain.profile.CustomerProfile;
import com.example.demo.customer.internal.domain.profile.CustomerProfileRepository;
import com.example.demo.customer.internal.external.LanguageGateway;
import com.example.demo.iam.AuthenticatedUser;
import com.example.demo.iam.Role;
import com.example.demo.language.Language;
import com.example.demo.security.TokenService;
import com.example.demo.shared.inputs.Email;
import jakarta.servlet.http.Cookie;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

/**
 * A customer changes the language they want to be dealt with in
 * ({@code POST /api/customer/preferences/language}).
 *
 * <p>The rule under test is that {@link Language} being a compile-time enum is <strong>not</strong> enough:
 * which languages the storefront offers is runtime state an admin owns, and a customer parked on a
 * switched-off one would silently receive English in every email with nothing to explain it. So an inactive
 * language is refused rather than accepted and ignored.
 *
 * <p>{@link LanguageGateway} is stubbed — deliberately, and at exactly the boundary it exists to draw. The
 * language module answers "is this on for the web?" from an in-memory cache invalidated by an async
 * after-commit listener, so a language switched on inside a rolled-back test transaction is never visible to
 * it. Stubbing the gateway makes every case here deterministic and keeps this test about the customer module's
 * own decision rather than about the language module's caching.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ChangePreferredLanguageTest {

    private static final String PATH = "/api/customer/preferences/language";

    private final UUID customer = UUID.randomUUID();

    @Autowired
    MockMvc mockMvc;

    @Autowired
    TokenService tokenService;

    @Autowired
    CustomerProfileRepository profiles;

    @Autowired
    ChangePreferredLanguageUseCase changeLanguage;

    @MockitoBean
    LanguageGateway languages;

    /** The storefront offers German and English; everything else is switched off. */
    @BeforeEach
    void storefrontOffersGermanAndEnglish() {
        when(languages.activeForWeb(Language.GERMAN)).thenReturn(true);
        when(languages.activeForWeb(Language.ENGLISH)).thenReturn(true);
    }

    private <B extends AbstractMockHttpServletRequestBuilder<B>> B asCustomer(B builder, UUID id) {
        return builder.header("Authorization", "Bearer " + tokenService.issue(new AuthenticatedUser(
                        id, new Email("c@example.com"), "C", Role.CUSTOMER, null, false)))
                .cookie(new Cookie("XSRF-TOKEN", "t")).header("X-XSRF-TOKEN", "t");
    }

    private Language preferredLanguageOf(UUID id) {
        return profiles.findById(id).orElseThrow().preferredLanguage();
    }

    private void profileFor(UUID id, Language current) {
        CustomerProfile profile = CustomerProfile.createFor(id);
        if (current != null) {
            profile.preferLanguage(current);
        }
        profiles.save(profile);
    }

    @Test
    void aCustomerSwitchesToALanguageTheStorefrontOffers() throws Exception {
        profileFor(customer, null);

        mockMvc.perform(asCustomer(post(PATH), customer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"language\":\"de\"}"))
                .andExpect(status().isNoContent());

        assertThat(preferredLanguageOf(customer)).isEqualTo(Language.GERMAN);
    }

    @Test
    void aRegionalTagIsAcceptedForTheLanguageItNames() throws Exception {
        profileFor(customer, null);

        mockMvc.perform(asCustomer(post(PATH), customer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"language\":\"de-DE\"}"))
                .andExpect(status().isNoContent());

        assertThat(preferredLanguageOf(customer)).isEqualTo(Language.GERMAN);
    }

    @Test
    void aLanguageTheStorefrontDoesNotOfferIsRefusedAndChangesNothing() throws Exception {
        profileFor(customer, Language.ENGLISH);

        // Italian is a language the platform speaks but the storefront has switched off
        mockMvc.perform(asCustomer(post(PATH), customer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"language\":\"it\"}"))
                .andExpect(status().isBadRequest());

        // refused, not silently ignored — the stored choice is untouched
        assertThat(preferredLanguageOf(customer)).isEqualTo(Language.ENGLISH);
    }

    @Test
    void aLanguageThePlatformDoesNotSpeakIsRefusedTheSameWay() throws Exception {
        profileFor(customer, Language.ENGLISH);

        mockMvc.perform(asCustomer(post(PATH), customer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"language\":\"ja\"}"))
                .andExpect(status().isBadRequest());

        assertThat(preferredLanguageOf(customer)).isEqualTo(Language.ENGLISH);
    }

    @Test
    void anEmptyLanguageIsRejected() throws Exception {
        profileFor(customer, null);

        mockMvc.perform(asCustomer(post(PATH), customer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"language\":\"  \"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void anAnonymousCallerCannotChangeAnything() throws Exception {
        mockMvc.perform(post(PATH)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"language\":\"de\"}"))
                .andExpect(status().is4xxClientError());
    }

    /**
     * The id comes from the token, never the body, so there is no parameter through which one customer could
     * aim this at another's profile.
     */
    @Test
    void theProfileChangedIsAlwaysTheCallersOwn() throws Exception {
        UUID other = UUID.randomUUID();
        profileFor(customer, null);
        profileFor(other, Language.ENGLISH);

        mockMvc.perform(asCustomer(post(PATH), customer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"language\":\"de\",\"userId\":\"" + other + "\"}"))
                .andExpect(status().isNoContent());

        assertThat(preferredLanguageOf(customer)).isEqualTo(Language.GERMAN);
        assertThat(preferredLanguageOf(other)).isEqualTo(Language.ENGLISH);
    }

    @Test
    void aCustomerWithNoProfileIsRefusedRatherThanGivenOne() {
        UUID stranger = UUID.randomUUID();

        assertThat(profiles.findById(stranger)).isEmpty();
        assertThatThrownBy(() -> changeLanguage.execute(stranger, Language.GERMAN))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(profiles.findById(stranger)).isEmpty();
    }

    @Test
    void aNullLanguageIsRefusedAtTheUseCase() {
        profileFor(customer, Language.ENGLISH);

        assertThatThrownBy(() -> changeLanguage.execute(customer, null))
                .isInstanceOf(IllegalArgumentException.class);

        assertThat(preferredLanguageOf(customer)).isEqualTo(Language.ENGLISH);
    }
}
