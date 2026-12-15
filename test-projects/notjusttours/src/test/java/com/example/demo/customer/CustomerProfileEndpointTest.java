package com.example.demo.customer;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.demo.customer.internal.domain.profile.CommunicationPreferences;
import com.example.demo.customer.internal.domain.profile.ConsentSource;
import com.example.demo.customer.internal.domain.profile.ContactDetails;
import com.example.demo.customer.internal.domain.profile.CustomerProfile;
import com.example.demo.customer.internal.domain.profile.CustomerProfileRepository;
import com.example.demo.iam.AuthenticatedUser;
import com.example.demo.iam.Role;
import com.example.demo.iam.SignupSource;
import com.example.demo.language.Language;
import com.example.demo.security.TokenService;
import com.example.demo.shared.inputs.Email;
import jakarta.servlet.http.Cookie;
import java.util.List;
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
 * {@code GET /api/customer/profile} — the one read behind the profile page.
 *
 * <p>What is worth pinning here is not the field list but the two things the page cannot get right on its
 * own: the {@code capabilities} block (whether this customer may change their email or password at all), and
 * the ranked channel list, where membership and order have to survive the round trip together.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class CustomerProfileEndpointTest {

    private static final String PATH = "/api/customer/profile";

    private final UUID customer = UUID.randomUUID();

    @Autowired
    MockMvc mockMvc;

    @Autowired
    TokenService tokenService;

    @Autowired
    CustomerProfileRepository profiles;

    private <B extends AbstractMockHttpServletRequestBuilder<B>> B asCustomer(B builder, UUID id) {
        return builder.header("Authorization", "Bearer " + tokenService.issue(new AuthenticatedUser(
                        id, new Email("c@example.com"), "C", Role.CUSTOMER, null, false)))
                .cookie(new Cookie("XSRF-TOKEN", "t")).header("X-XSRF-TOKEN", "t");
    }

    private CustomerProfile seed(UUID id, SignupSource source) {
        CustomerProfile profile = CustomerProfile.createFor(id);
        profile.recordAccountDetails("ada@example.com", "Ada", "Lovelace", source);
        profile.preferLanguage(Language.GERMAN);
        return profiles.save(profile);
    }

    @Test
    void servesTheWholeProfileInOneRead() throws Exception {
        seed(customer, SignupSource.EMAIL);

        mockMvc.perform(asCustomer(get(PATH), customer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(customer.toString()))
                .andExpect(jsonPath("$.identity.email").value("ada@example.com"))
                .andExpect(jsonPath("$.identity.displayName").value("Ada Lovelace"))
                .andExpect(jsonPath("$.identity.signupSource").value("EMAIL"))
                .andExpect(jsonPath("$.locale.language").value("GERMAN"))
                .andExpect(jsonPath("$.communications.categories").isArray())
                .andExpect(jsonPath("$.activity.memberSince").exists());
    }

    /** An email + password account owns a password but not its sign-in address. */
    @Test
    void anEmailAccountMayChangeItsPasswordButNotItsEmail() throws Exception {
        seed(customer, SignupSource.EMAIL);

        mockMvc.perform(asCustomer(get(PATH), customer))
                .andExpect(jsonPath("$.capabilities.canChangeEmail").value(false))
                .andExpect(jsonPath("$.capabilities.canChangePassword").value(true));
    }

    /** A social account is the mirror image: no password exists to change, the address is just a contact. */
    @Test
    void aSocialAccountMayChangeItsEmailButHasNoPassword() throws Exception {
        seed(customer, SignupSource.GOOGLE);

        mockMvc.perform(asCustomer(get(PATH), customer))
                .andExpect(jsonPath("$.capabilities.canChangeEmail").value(true))
                .andExpect(jsonPath("$.capabilities.canChangePassword").value(false));
    }

    /**
     * A profile predating the signup source being recorded answers "no" to both rather than guessing — a
     * guess would render a form that cannot work.
     */
    @Test
    void anUnknownSignupSourceOffersNeither() throws Exception {
        seed(customer, null);

        mockMvc.perform(asCustomer(get(PATH), customer))
                .andExpect(jsonPath("$.capabilities.canChangeEmail").value(false))
                .andExpect(jsonPath("$.capabilities.canChangePassword").value(false));
    }

    @Test
    void unsubscribingIsOfferedOnlyWhileThereIsAConsentToWithdraw() throws Exception {
        CustomerProfile profile = seed(customer, SignupSource.EMAIL);

        mockMvc.perform(asCustomer(get(PATH), customer))
                .andExpect(jsonPath("$.capabilities.canUnsubscribe").value(false))
                .andExpect(jsonPath("$.communications.marketing.granted").value(false));

        profile.consentToMarketing(ConsentSource.CHECKOUT);
        profiles.save(profile);

        mockMvc.perform(asCustomer(get(PATH), customer))
                .andExpect(jsonPath("$.capabilities.canUnsubscribe").value(true))
                .andExpect(jsonPath("$.communications.marketing.granted").value(true))
                .andExpect(jsonPath("$.communications.marketing.source").value("CHECKOUT"));
    }

    /** Membership and order both survive, and the derived views agree with the list they came from. */
    @Test
    void theRankedChannelListIsServedInTheCustomersOwnOrder() throws Exception {
        CustomerProfile profile = seed(customer, SignupSource.EMAIL);
        CommunicationPreferences current = profile.communications();
        profile.updateCommunications(new CommunicationPreferences(true, true, true, false, false, false,
                List.of(ContactChannel.PHONE, ContactChannel.WHATSAPP, ContactChannel.EMAIL),
                current.marketingConsent()));
        profile.updateContact(ContactDetails.onOneNumber("+20 100 111 2233"));
        profiles.save(profile);

        mockMvc.perform(asCustomer(get(PATH), customer))
                .andExpect(jsonPath("$.communications.channels.ranked[0]").value("PHONE"))
                .andExpect(jsonPath("$.communications.channels.preferred").value("PHONE"))
                // PHONE is rankable but nothing automated sends on it, so it is absent from dispatchable
                .andExpect(jsonPath("$.communications.channels.dispatchable[0]").value("WHATSAPP"))
                .andExpect(jsonPath("$.communications.channels.dispatchable[1]").value("EMAIL"))
                .andExpect(jsonPath("$.contact.whatsapp").value("+20 100 111 2233"))
                .andExpect(jsonPath("$.contact.whatsappSameAsPhone").value(true));
    }

    @Test
    void theLanguageSelectorIsHandedTheLanguagesTheStorefrontOffers() throws Exception {
        seed(customer, SignupSource.EMAIL);

        mockMvc.perform(asCustomer(get(PATH), customer))
                .andExpect(jsonPath("$.locale.availableLanguages").isArray());
    }

    /** Provisioning is asynchronous; a page loaded inside that window gets a retryable 404, not a fake profile. */
    @Test
    void aCustomerWithNoProfileYetGets404() throws Exception {
        mockMvc.perform(asCustomer(get(PATH), UUID.randomUUID()))
                .andExpect(status().isNotFound());
    }

    @Test
    void anAnonymousCallerGetsNothing() throws Exception {
        mockMvc.perform(get(PATH)).andExpect(status().is4xxClientError());
    }

    /** The id is taken from the token; there is no parameter that could aim this at another customer. */
    @Test
    void theProfileServedIsAlwaysTheCallersOwn() throws Exception {
        UUID other = UUID.randomUUID();
        seed(customer, SignupSource.EMAIL);
        CustomerProfile victim = CustomerProfile.createFor(other);
        victim.recordAccountDetails("someone@else.com", "Someone", "Else", SignupSource.EMAIL);
        profiles.save(victim);

        mockMvc.perform(asCustomer(get(PATH), customer))
                .andExpect(jsonPath("$.id").value(customer.toString()))
                .andExpect(jsonPath("$.identity.email").value("ada@example.com"));
    }
}
