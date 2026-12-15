package com.example.demo.customer;

import com.example.demo.customer.ContactChannel;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.demo.customer.internal.domain.profile.CommunicationPreferences;
import com.example.demo.customer.internal.domain.profile.ConsentSource;
import com.example.demo.customer.internal.domain.profile.ContactDetails;
import com.example.demo.customer.internal.domain.profile.MarketingConsent;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * The rules a customer's communication settings must not be able to break: booking updates are not optional,
 * marketing cannot outrun its consent record, and a preferred channel must be one we can actually deliver on.
 * Pure value objects — no Spring, no database.
 */
class CommunicationPreferencesTest {

    private static final List<ContactChannel> ALL_CHANNELS =
            List.of(ContactChannel.WHATSAPP, ContactChannel.EMAIL, ContactChannel.SMS);

    private static CommunicationPreferences everythingOn(MarketingConsent consent) {
        return new CommunicationPreferences(true, true, true, true, true, true, ALL_CHANNELS, consent);
    }

    // ── booking updates are not a preference ────────────────────────────────────────────────────────

    @Test
    void bookingUpdatesStayOnHoweverTheyAreConstructed() {
        CommunicationPreferences off = new CommunicationPreferences(false, false, false, false, false, false,
                List.of(), MarketingConsent.none());

        assertThat(off.bookingUpdates()).isTrue();
        assertThat(off.allows(MessageCategory.BOOKING_UPDATES)).isTrue();
        // and it always has a way out: email needs no opt-in
        assertThat(off.allowsOn(MessageCategory.BOOKING_UPDATES, ContactChannel.EMAIL)).isTrue();
    }

    // ── marketing cannot outrun its consent ─────────────────────────────────────────────────────────

    @Test
    void marketingCategoriesAreSilentWithoutAConsentRecord() {
        CommunicationPreferences claimed = everythingOn(MarketingConsent.none());

        assertThat(claimed.promotions()).isFalse();
        assertThat(claimed.newsletter()).isFalse();
        assertThat(claimed.abandonedCart()).isFalse();
        // the service categories are unaffected — they never needed consent
        assertThat(claimed.allows(MessageCategory.TRIP_REMINDERS)).isTrue();
        assertThat(claimed.allows(MessageCategory.REVIEW_REQUESTS)).isTrue();
    }

    @Test
    void marketingCategoriesSurviveAStandingConsent() {
        CommunicationPreferences consented = everythingOn(MarketingConsent.givenVia(ConsentSource.CHECKOUT));

        assertThat(consented.allows(MessageCategory.PROMOTIONS)).isTrue();
        assertThat(consented.allows(MessageCategory.NEWSLETTER)).isTrue();
        assertThat(consented.allowedCategories()).containsExactlyInAnyOrder(MessageCategory.values());
    }

    @Test
    void withdrawingConsentSilencesEveryMarketingCategoryAtOnce() {
        CommunicationPreferences consented = everythingOn(MarketingConsent.givenVia(ConsentSource.REGISTRATION));

        CommunicationPreferences withdrawn = consented.withMarketingConsentWithdrawn();

        assertThat(withdrawn.allows(MessageCategory.PROMOTIONS)).isFalse();
        assertThat(withdrawn.allows(MessageCategory.NEWSLETTER)).isFalse();
        assertThat(withdrawn.allows(MessageCategory.ABANDONED_CART)).isFalse();
        // ...without touching what they are still owed about their own trips
        assertThat(withdrawn.allows(MessageCategory.BOOKING_UPDATES)).isTrue();
        assertThat(withdrawn.allows(MessageCategory.TRIP_REMINDERS)).isTrue();
        // and the proof of when they unsubscribed is kept, not erased
        assertThat(withdrawn.marketingConsent().withdrawnAt()).isNotNull();
        assertThat(withdrawn.marketingConsent().givenAt()).isNotNull();
    }

    @Test
    void consentingGrantsPermissionWithoutSubscribingThemToAnything() {
        CommunicationPreferences consented = CommunicationPreferences.defaults()
                .withMarketingConsent(ConsentSource.PROFILE_SETTINGS);

        assertThat(consented.marketingConsent().standing()).isTrue();
        // permission, not a subscription: they still choose what to receive
        assertThat(consented.allows(MessageCategory.PROMOTIONS)).isFalse();
        assertThat(consented.allows(MessageCategory.NEWSLETTER)).isFalse();
    }

    @Test
    void aNewProfileIsMarketedToByNobody() {
        CommunicationPreferences defaults = CommunicationPreferences.defaults();

        assertThat(defaults.marketingConsent().standing()).isFalse();
        assertThat(defaults.allowedCategories()).containsExactlyInAnyOrder(
                MessageCategory.BOOKING_UPDATES, MessageCategory.TRIP_REMINDERS, MessageCategory.REVIEW_REQUESTS);
    }

    // ── the channel gate ────────────────────────────────────────────────────────────────────────────

    @Test
    void aCategoryGoesOutOnlyWhereBothGatesAreOpen() {
        CommunicationPreferences emailOnly = CommunicationPreferences.defaults();

        assertThat(emailOnly.allowsOn(MessageCategory.TRIP_REMINDERS, ContactChannel.EMAIL)).isTrue();
        assertThat(emailOnly.allowsOn(MessageCategory.TRIP_REMINDERS, ContactChannel.SMS)).isFalse();
        assertThat(emailOnly.allowsOn(MessageCategory.TRIP_REMINDERS, ContactChannel.WHATSAPP)).isFalse();

        CommunicationPreferences onWhatsapp = new CommunicationPreferences(true, true, true, false, false, false,
                List.of(ContactChannel.WHATSAPP), MarketingConsent.none());
        assertThat(onWhatsapp.allowsOn(MessageCategory.TRIP_REMINDERS, ContactChannel.WHATSAPP)).isTrue();
        // the channel being open does not open a category that is shut
        assertThat(onWhatsapp.allowsOn(MessageCategory.PROMOTIONS, ContactChannel.WHATSAPP)).isFalse();
    }

    @Test
    void nothingAutomatedIsEverSentByPhoneCall() {
        CommunicationPreferences all = everythingOn(MarketingConsent.givenVia(ConsentSource.CHECKOUT));

        // PHONE means "an agent may ring me", not a channel this system dispatches on
        assertThat(all.allowsOn(MessageCategory.BOOKING_UPDATES, ContactChannel.PHONE)).isFalse();
        assertThat(all.allowsOn(MessageCategory.PROMOTIONS, ContactChannel.PHONE)).isFalse();
    }

    // ── the consent record itself ───────────────────────────────────────────────────────────────────

    @Test
    void aConsentRecordCannotBeIncoherent() {
        assertThatThrownBy(() -> new MarketingConsent(null, ConsentSource.CHECKOUT, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new MarketingConsent(null, null, Instant.now()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new MarketingConsent(Instant.parse("2026-07-01T00:00:00Z"),
                ConsentSource.CHECKOUT, Instant.parse("2026-06-01T00:00:00Z")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void anImportedConsentIsHonouredButNotTreatedAsEvidence() {
        MarketingConsent imported = new MarketingConsent(Instant.parse("2026-01-01T00:00:00Z"),
                ConsentSource.LEGACY_IMPORT, null);

        assertThat(imported.standing()).isTrue();   // we honour it
        assertThat(imported.verified()).isFalse();  // but it proves nothing — re-confirm it
    }

    @Test
    void reConsentingAfterAWithdrawalStartsAFreshRecord() {
        MarketingConsent withdrawn = MarketingConsent.givenVia(ConsentSource.REGISTRATION).withdrawn();

        MarketingConsent again = MarketingConsent.givenVia(ConsentSource.NEWSLETTER_FORM);

        assertThat(withdrawn.standing()).isFalse();
        assertThat(again.standing()).isTrue();
        assertThat(again.withdrawnAt()).isNull();
        assertThat(again.source()).isEqualTo(ConsentSource.NEWSLETTER_FORM);
    }

    // ── reaching them ───────────────────────────────────────────────────────────────────────────────

    @Test
    void whatsappFollowsThePhoneUnlessItIsGenuinelyDifferent() {
        ContactDetails same = ContactDetails.onOneNumber("+20 100 111 2233");
        assertThat(same.whatsapp()).isEqualTo("+20 100 111 2233");
        assertThat(same.whatsappNumber()).isNull(); // not stored twice, so it cannot drift

        ContactDetails split = new ContactDetails("+20 100 111 2233", false, "+49 170 9998877");
        assertThat(split.whatsapp()).isEqualTo("+49 170 9998877");
        assertThat(split.phone()).isEqualTo("+20 100 111 2233");
    }

    @Test
    void aWhatsappNumberEqualToThePhoneCollapsesIntoTheSameNumber() {
        ContactDetails details = new ContactDetails("+20 100 111 2233", false, "+20 100 111 2233");

        assertThat(details.whatsappSameAsPhone()).isTrue();
        assertThat(details.whatsappNumber()).isNull();
        assertThat(details.whatsapp()).isEqualTo("+20 100 111 2233");
    }

    @Test
    void whatsappCannotFollowThePhoneOnAPhonelessProfileEvenWithTheFlagSet() {
        ContactDetails details = new ContactDetails(null, true, null);

        assertThat(details.whatsappSameAsPhone()).isFalse(); // nothing to follow
        assertThat(details.hasWhatsapp()).isFalse();
    }

    // ── the ranked channel list ─────────────────────────────────────────────────────────────────────

    /**
     * The whole point of collapsing the old {@code preferredChannel} + opt-in booleans into one list: a
     * profile could previously say "prefer WhatsApp" while WhatsApp was switched off, and the send path
     * silently ignored the preference. One list cannot disagree with itself.
     */
    @Test
    void membershipIsTheOptInAndOrderIsThePreference() {
        CommunicationPreferences preferences = new CommunicationPreferences(true, true, true, false, false, false,
                List.of(ContactChannel.WHATSAPP, ContactChannel.EMAIL), MarketingConsent.none());

        assertThat(preferences.preferredChannel()).isEqualTo(ContactChannel.WHATSAPP);
        assertThat(preferences.allowsChannel(ContactChannel.WHATSAPP)).isTrue();
        assertThat(preferences.allowsChannel(ContactChannel.SMS)).isFalse();
        assertThat(preferences.allowsOn(MessageCategory.TRIP_REMINDERS, ContactChannel.WHATSAPP)).isTrue();
    }

    @Test
    void emailIsAlwaysInTheListEvenWhenACallerLeavesItOut() {
        CommunicationPreferences preferences = new CommunicationPreferences(true, true, true, false, false, false,
                List.of(ContactChannel.SMS), MarketingConsent.none());

        assertThat(preferences.channels()).containsExactly(ContactChannel.SMS, ContactChannel.EMAIL);
        // ...and an empty list leaves a reachable customer, not an unreachable one
        assertThat(CommunicationPreferences.defaults().channels()).containsExactly(ContactChannel.EMAIL);
    }

    @Test
    void reRankingIsIdempotentAndDuplicatesCollapseFirstPositionWinning() {
        CommunicationPreferences preferences = new CommunicationPreferences(true, true, true, false, false, false,
                List.of(ContactChannel.SMS, ContactChannel.EMAIL, ContactChannel.SMS), MarketingConsent.none());

        assertThat(preferences.channels()).containsExactly(ContactChannel.SMS, ContactChannel.EMAIL);
        assertThat(preferences.preferredChannel()).isEqualTo(ContactChannel.SMS);
    }

    /**
     * PHONE is rankable — "call me first" is a real instruction to an agent — but no automated send may use
     * it, so it never appears in the dispatchable subset.
     */
    @Test
    void phoneCanBeRankedFirstAndIsStillNeverDispatchedOn() {
        CommunicationPreferences preferences = new CommunicationPreferences(true, true, true, false, false, false,
                List.of(ContactChannel.PHONE, ContactChannel.WHATSAPP), MarketingConsent.none());

        assertThat(preferences.preferredChannel()).isEqualTo(ContactChannel.PHONE);
        assertThat(preferences.allowsChannel(ContactChannel.PHONE)).isTrue();
        assertThat(preferences.dispatchableChannels())
                .containsExactly(ContactChannel.WHATSAPP, ContactChannel.EMAIL);
        assertThat(preferences.allowsOn(MessageCategory.TRIP_REMINDERS, ContactChannel.PHONE)).isFalse();
    }
}
