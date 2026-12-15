package com.example.demo.customer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.demo.customer.internal.domain.profile.ConsentSource;
import com.example.demo.customer.internal.domain.profile.CustomerProfile;
import com.example.demo.customer.internal.domain.profile.CustomerProfileRepository;
import com.example.demo.customer.internal.domain.profile.SkillLevel;
import com.example.demo.iam.AuthenticatedUser;
import com.example.demo.iam.Role;
import com.example.demo.iam.SignupSource;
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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

/**
 * The profile edits: {@code PATCH /api/customer/profile/{identity,email,contact,communications,travel}}.
 *
 * <p>Weighted towards what strict validation is <em>for</em> — the inputs that must be refused. A settings
 * form that is told "saved" while the server quietly did something else is worse than one that errors.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class CustomerProfilePatchTest {

    private static final String BASE = "/api/customer/profile";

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
                .cookie(new Cookie("XSRF-TOKEN", "t")).header("X-XSRF-TOKEN", "t")
                .contentType(MediaType.APPLICATION_JSON);
    }

    private CustomerProfile seed(SignupSource source) {
        CustomerProfile profile = CustomerProfile.createFor(customer);
        profile.recordAccountDetails("ada@example.com", "Ada", "Lovelace", source);
        return profiles.save(profile);
    }

    private CustomerProfile reload() {
        return profiles.findById(customer).orElseThrow();
    }

    // ── identity ────────────────────────────────────────────────────────────────────────────────────

    @Test
    void aCustomerEditsTheNameTheyTravelUnder() throws Exception {
        seed(SignupSource.EMAIL);

        mockMvc.perform(asCustomer(patch(BASE + "/identity"))
                        .content("""
                                {"firstName":"Mahmoud","lastName":"Ahmed","nationality":"eg",
                                 "birthdate":"1990-04-02"}"""))
                .andExpect(status().isNoContent());

        CustomerProfile profile = reload();
        assertThat(profile.displayName()).isEqualTo("Mahmoud Ahmed");
        assertThat(profile.nationality()).isEqualTo("EG"); // normalised by the domain
    }

    @Test
    void bothNamesAreRequiredWhenEditing() throws Exception {
        seed(SignupSource.EMAIL);

        mockMvc.perform(asCustomer(patch(BASE + "/identity"))
                        .content("{\"firstName\":\"Mahmoud\"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(asCustomer(patch(BASE + "/identity"))
                        .content("{\"firstName\":\"  \",\"lastName\":\"Ahmed\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void aNameWithDigitsOrControlCharactersIsRefused() throws Exception {
        seed(SignupSource.EMAIL);

        mockMvc.perform(asCustomer(patch(BASE + "/identity"))
                        .content("{\"firstName\":\"Robert123\",\"lastName\":\"Tables\"}"))
                .andExpect(status().isBadRequest());
        // ...while the marks real names carry are accepted
        mockMvc.perform(asCustomer(patch(BASE + "/identity"))
                        .content("{\"firstName\":\"Jean-Luc\",\"lastName\":\"O'Brien\"}"))
                .andExpect(status().isNoContent());
    }

    @Test
    void aBirthdateInTheFutureAndABadCountryCodeAreRefused() throws Exception {
        seed(SignupSource.EMAIL);

        mockMvc.perform(asCustomer(patch(BASE + "/identity"))
                        .content("{\"firstName\":\"A\",\"lastName\":\"B\",\"birthdate\":\"2999-01-01\"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(asCustomer(patch(BASE + "/identity"))
                        .content("{\"firstName\":\"A\",\"lastName\":\"B\",\"nationality\":\"EGY\"}"))
                .andExpect(status().isBadRequest());
    }

    // ── email: the rule the domain owns ─────────────────────────────────────────────────────────────

    /** The address is the sign-in identifier for a password account, so the aggregate refuses. */
    @Test
    void anEmailAccountCannotChangeItsAddress() throws Exception {
        seed(SignupSource.EMAIL);

        mockMvc.perform(asCustomer(patch(BASE + "/email"))
                        .content("{\"email\":\"new@example.com\"}"))
                .andExpect(status().isConflict());

        assertThat(reload().email()).isEqualTo("ada@example.com");
    }

    @Test
    void aSocialAccountMayCorrectTheAddressTheProviderGaveUs() throws Exception {
        seed(SignupSource.GOOGLE);

        mockMvc.perform(asCustomer(patch(BASE + "/email"))
                        .content("{\"email\":\"new@example.com\"}"))
                .andExpect(status().isNoContent());

        assertThat(reload().email()).isEqualTo("new@example.com");
    }

    @Test
    void aMalformedAddressIsRefusedBeforeTheDomainSeesIt() throws Exception {
        seed(SignupSource.GOOGLE);

        mockMvc.perform(asCustomer(patch(BASE + "/email")).content("{\"email\":\"not-an-address\"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(asCustomer(patch(BASE + "/email")).content("{\"email\":\"\"}"))
                .andExpect(status().isBadRequest());
    }

    // ── contact ─────────────────────────────────────────────────────────────────────────────────────

    @Test
    void contradictoryWhatsappInputIsRefusedRatherThanGuessed() throws Exception {
        seed(SignupSource.EMAIL);

        // "same as phone" AND a separate number are two different claims
        mockMvc.perform(asCustomer(patch(BASE + "/contact"))
                        .content("""
                                {"phone":"+20 100 111 2233","whatsappSameAsPhone":true,
                                 "whatsappNumber":"+49 170 9998877"}"""))
                .andExpect(status().isBadRequest());

        // nothing can follow a phone that was not given
        mockMvc.perform(asCustomer(patch(BASE + "/contact"))
                        .content("{\"whatsappSameAsPhone\":true}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void aNumberThatCouldNotBeDialledIsRefused() throws Exception {
        seed(SignupSource.EMAIL);

        mockMvc.perform(asCustomer(patch(BASE + "/contact")).content("{\"phone\":\"12345\"}"))
                .andExpect(status().isBadRequest());   // too few digits to be a real number
        mockMvc.perform(asCustomer(patch(BASE + "/contact")).content("{\"phone\":\"not a phone\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void aFormattedNumberIsAcceptedAndWhatsappFollowsIt() throws Exception {
        seed(SignupSource.EMAIL);

        mockMvc.perform(asCustomer(patch(BASE + "/contact"))
                        .content("{\"phone\":\"+20 (100) 111-2233\",\"whatsappSameAsPhone\":true}"))
                .andExpect(status().isNoContent());

        assertThat(reload().contact().whatsapp()).isEqualTo("+20 (100) 111-2233");
    }

    // ── communications ──────────────────────────────────────────────────────────────────────────────

    @Test
    void aMarketingCategoryWithoutConsentIsRefusedNotSilentlyDropped() throws Exception {
        seed(SignupSource.EMAIL);

        mockMvc.perform(asCustomer(patch(BASE + "/communications"))
                        .content("{\"categories\":[\"PROMOTIONS\"],\"channels\":[\"EMAIL\"]}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void theSameCategoryIsAcceptedOnceConsentStands() throws Exception {
        CustomerProfile profile = seed(SignupSource.EMAIL);
        profile.consentToMarketing(ConsentSource.PROFILE_SETTINGS);
        profiles.save(profile);

        mockMvc.perform(asCustomer(patch(BASE + "/communications"))
                        .content("{\"categories\":[\"PROMOTIONS\"],\"channels\":[\"WHATSAPP\",\"EMAIL\"]}"))
                .andExpect(status().isNoContent());

        assertThat(reload().communications().allows(MessageCategory.PROMOTIONS)).isTrue();
        assertThat(reload().communications().preferredChannel()).isEqualTo(ContactChannel.WHATSAPP);
    }

    @Test
    void emailCannotBeRemovedFromTheChannelListAndDuplicatesAreRefused() throws Exception {
        seed(SignupSource.EMAIL);

        mockMvc.perform(asCustomer(patch(BASE + "/communications"))
                        .content("{\"categories\":[],\"channels\":[\"SMS\"]}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(asCustomer(patch(BASE + "/communications"))
                        .content("{\"categories\":[],\"channels\":[\"EMAIL\",\"EMAIL\"]}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(asCustomer(patch(BASE + "/communications"))
                        .content("{\"categories\":[],\"channels\":[]}"))
                .andExpect(status().isBadRequest());
    }

    /** Booking updates are not a switch — omitting them is not a claim, so the request still succeeds. */
    @Test
    void bookingUpdatesSurviveACategoryListThatOmitsThem() throws Exception {
        seed(SignupSource.EMAIL);

        mockMvc.perform(asCustomer(patch(BASE + "/communications"))
                        .content("{\"categories\":[\"TRIP_REMINDERS\"],\"channels\":[\"EMAIL\"]}"))
                .andExpect(status().isNoContent());

        assertThat(reload().communications().allows(MessageCategory.BOOKING_UPDATES)).isTrue();
        assertThat(reload().communications().allows(MessageCategory.REVIEW_REQUESTS)).isFalse();
    }

    // ── travel ──────────────────────────────────────────────────────────────────────────────────────

    @Test
    void travelPreferencesAreReplacedWholesale() throws Exception {
        seed(SignupSource.EMAIL);

        mockMvc.perform(asCustomer(patch(BASE + "/travel"))
                        .content("{\"diveLevel\":\"ADVANCED\",\"dietaryNotes\":\"no shellfish\"}"))
                .andExpect(status().isNoContent());

        assertThat(reload().travel().diveLevel()).isEqualTo(SkillLevel.ADVANCED);
        assertThat(reload().travel().dietaryNotes()).isEqualTo("no shellfish");
        assertThat(reload().travel().surfLevel()).isEqualTo(SkillLevel.NONE); // omitted reads as not declared
    }

    @Test
    void anOverlongNoteIsRefused() throws Exception {
        seed(SignupSource.EMAIL);

        mockMvc.perform(asCustomer(patch(BASE + "/travel"))
                        .content("{\"dietaryNotes\":\"" + "x".repeat(1001) + "\"}"))
                .andExpect(status().isBadRequest());
    }

    // ── scope ───────────────────────────────────────────────────────────────────────────────────────

    @Test
    void anAnonymousCallerCannotPatchAnything() throws Exception {
        mockMvc.perform(patch(BASE + "/identity").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"firstName\":\"A\",\"lastName\":\"B\"}"))
                .andExpect(status().is4xxClientError());
    }
}
