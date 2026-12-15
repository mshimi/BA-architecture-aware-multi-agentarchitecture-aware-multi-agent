package com.example.demo.customer;

import com.example.demo.customer.ContactChannel;
import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.customer.internal.domain.profile.CommunicationPreferences;
import com.example.demo.customer.internal.domain.profile.ConsentSource;
import com.example.demo.customer.internal.domain.profile.ContactDetails;
import com.example.demo.customer.internal.domain.profile.CustomerProfile;
import com.example.demo.customer.internal.domain.profile.CustomerProfileRepository;
import com.example.demo.customer.internal.domain.profile.MarketingConsent;
import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/**
 * The communication settings survive a round trip through the real schema — which is the part unit tests
 * cannot prove. {@code MarketingConsent} is an {@code @Embeddable} nested inside another one, and V24's
 * columns have to line up with the mapping exactly or the consent silently reads back as "never given",
 * which would look like every customer unsubscribing themselves.
 */
@SpringBootTest
@Transactional
class CustomerProfileCommunicationIntegrationTest {

    @Autowired
    CustomerProfileRepository profiles;

    @Autowired
    CustomerQueries queries;

    @Autowired
    EntityManager em;

    private CustomerProfile saved(UUID userId) {
        em.flush();
        em.clear();
        return profiles.findById(userId).orElseThrow();
    }

    @Test
    void theConsentRecordAndEveryCategorySurviveTheRoundTrip() {
        UUID userId = UUID.randomUUID();
        CustomerProfile profile = CustomerProfile.createFor(userId);
        profile.updateContact(new ContactDetails("+20 100 111 2233", false, "+49 170 9998877"));
        profile.consentToMarketing(ConsentSource.CHECKOUT);
        CommunicationPreferences current = profile.communications();
        profile.updateCommunications(new CommunicationPreferences(true, true, false, true, true, false,
                List.of(ContactChannel.WHATSAPP, ContactChannel.SMS, ContactChannel.EMAIL),
                current.marketingConsent()));
        profiles.save(profile);

        CustomerProfile reloaded = saved(userId);
        CommunicationPreferences preferences = reloaded.communications();

        assertThat(preferences.marketingConsent().standing()).isTrue();
        assertThat(preferences.marketingConsent().source()).isEqualTo(ConsentSource.CHECKOUT);
        assertThat(preferences.marketingConsent().givenAt()).isNotNull();
        assertThat(preferences.allowedCategories()).containsExactlyInAnyOrder(
                MessageCategory.BOOKING_UPDATES, MessageCategory.TRIP_REMINDERS,
                MessageCategory.PROMOTIONS, MessageCategory.NEWSLETTER);
        assertThat(preferences.reviewRequests()).isFalse();
        // the ranked list survives the round trip in the customer's own order
        assertThat(preferences.channels())
                .containsExactly(ContactChannel.WHATSAPP, ContactChannel.SMS, ContactChannel.EMAIL);
        assertThat(preferences.preferredChannel()).isEqualTo(ContactChannel.WHATSAPP);

        // the separate WhatsApp number is kept apart from the phone
        assertThat(reloaded.contact().phone()).isEqualTo("+20 100 111 2233");
        assertThat(reloaded.contact().whatsapp()).isEqualTo("+49 170 9998877");
        assertThat(reloaded.contact().whatsappSameAsPhone()).isFalse();
    }

    @Test
    void aWithdrawalIsPersistedAsAWithdrawalNotAsAMissingConsent() {
        UUID userId = UUID.randomUUID();
        CustomerProfile profile = CustomerProfile.createFor(userId);
        profile.consentToMarketing(ConsentSource.REGISTRATION);
        profile.withdrawMarketingConsent();
        profiles.save(profile);

        MarketingConsent consent = saved(userId).communications().marketingConsent();

        assertThat(consent.standing()).isFalse();
        // both dates are on file: proving they were unsubscribed on time needs the date, not an empty column
        assertThat(consent.givenAt()).isNotNull();
        assertThat(consent.withdrawnAt()).isNotNull();
        assertThat(consent.source()).isEqualTo(ConsentSource.REGISTRATION);
    }

    @Test
    void aFreshProfilePersistsWithNothingMarketingAndNoConsent() {
        UUID userId = UUID.randomUUID();
        profiles.save(CustomerProfile.createFor(userId));

        CommunicationPreferences preferences = saved(userId).communications();

        assertThat(preferences.marketingConsent().givenAt()).isNull();
        assertThat(preferences.marketingConsent().source()).isNull();
        assertThat(preferences.allowedCategories()).containsExactlyInAnyOrder(
                MessageCategory.BOOKING_UPDATES, MessageCategory.TRIP_REMINDERS, MessageCategory.REVIEW_REQUESTS);
    }

    @Test
    void thePublicPortReportsWhatMayBeSentAndWhere() {
        UUID userId = UUID.randomUUID();
        CustomerProfile profile = CustomerProfile.createFor(userId);
        profile.updateContact(ContactDetails.onOneNumber("+20 100 111 2233"));
        profile.consentToMarketing(ConsentSource.NEWSLETTER_FORM);
        CommunicationPreferences current = profile.communications();
        profile.updateCommunications(new CommunicationPreferences(true, true, true, false, true, false,
                List.of(ContactChannel.WHATSAPP, ContactChannel.EMAIL), current.marketingConsent()));
        profiles.save(profile);
        em.flush();
        em.clear();

        CustomerQueries.CommunicationConsent consent = queries.communicationConsent(userId).orElseThrow();

        assertThat(consent.allows(MessageCategory.NEWSLETTER)).isTrue();
        assertThat(consent.allows(MessageCategory.PROMOTIONS)).isFalse();
        assertThat(consent.channels()).containsExactly(ContactChannel.WHATSAPP, ContactChannel.EMAIL);
        assertThat(consent.whatsappNumber()).isEqualTo("+20 100 111 2233"); // follows the phone
        assertThat(consent.allowsWhatsapp(MessageCategory.NEWSLETTER)).isTrue();
        assertThat(consent.allowsWhatsapp(MessageCategory.PROMOTIONS)).isFalse();
        assertThat(consent.channels()).doesNotContain(ContactChannel.SMS);
    }

    @Test
    void aCustomerWithNoProfileGrantsNothing() {
        assertThat(queries.communicationConsent(UUID.randomUUID())).isEmpty();
    }

    @Test
    void whatsappCannotBeActedOnWithoutANumberEvenWhenOptedIn() {
        UUID userId = UUID.randomUUID();
        CustomerProfile profile = CustomerProfile.createFor(userId);
        CommunicationPreferences current = profile.communications();
        profile.updateCommunications(new CommunicationPreferences(true, true, true, false, false, false,
                List.of(ContactChannel.WHATSAPP, ContactChannel.EMAIL), current.marketingConsent()));
        profiles.save(profile);
        em.flush();
        em.clear();

        CustomerQueries.CommunicationConsent consent = queries.communicationConsent(userId).orElseThrow();

        assertThat(consent.channels()).contains(ContactChannel.WHATSAPP);  // they ranked it
        assertThat(consent.whatsappNumber()).isNull();                     // ...but gave us no number
        assertThat(consent.allowsWhatsapp(MessageCategory.TRIP_REMINDERS)).isFalse();
    }
}
