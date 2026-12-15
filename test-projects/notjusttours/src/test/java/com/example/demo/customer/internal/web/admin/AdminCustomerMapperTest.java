package com.example.demo.customer.internal.web.admin;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.customer.ContactChannel;
import com.example.demo.customer.MessageCategory;
import com.example.demo.customer.internal.domain.profile.CommunicationPreferences;
import com.example.demo.customer.internal.domain.profile.ConsentSource;
import com.example.demo.customer.internal.domain.profile.ContactDetails;
import com.example.demo.customer.internal.domain.profile.MarketingConsent;
import com.example.demo.customer.internal.domain.profile.MarketingState;
import com.example.demo.customer.internal.domain.profile.SkillLevel;
import com.example.demo.customer.internal.domain.profile.TravelActivity;
import com.example.demo.customer.internal.domain.profile.TravelPreferences;
import com.example.demo.customer.internal.queries.views.CustomerRow;
import com.example.demo.customer.internal.web.admin.views.CustomerView.CustomerDetailsView;
import com.example.demo.customer.internal.web.admin.views.CustomerView.CustomerSummary;
import com.example.demo.customer.internal.web.admin.views.CustomerViewParts.ContactRouteView;
import com.example.demo.customer.internal.web.admin.views.CustomerViewParts.FlagView;
import com.example.demo.customer.internal.web.admin.views.CustomerViewParts.MessagePermissionView;
import com.example.demo.iam.SignupSource;
import com.example.demo.language.Language;
import com.example.demo.shared.domain.money.Currency;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * The derivations the admin console would otherwise have to make itself — a channel's usability, a category's
 * permission and where it would land, the consent verdict, completeness and the badges.
 *
 * <p>Plain unit tests: the mapper takes a row and returns a view, so the interesting cases are all constructible
 * by hand and none of them needs a database.
 */
class AdminCustomerMapperTest {

    private final AdminCustomerMapper mapper = new AdminCustomerMapper();

    @Test
    void profileUpdateTimeRemainsDistinctFromCreationAndActivity() {
        var details = mapper.toDetails(row().build());
        assertThat(details.lifecycle().updatedAt()).isEqualTo(Instant.parse("2026-09-01T12:34:56Z"));
        assertThat(details.lifecycle().memberSince()).isNotEqualTo(details.lifecycle().updatedAt());
    }

    // ── reachability ────────────────────────────────────────────────────────────────────────────────

    @Test
    void whatsappResolvesThroughTheSameAsPhoneRuleAndReportsTheNumberItWouldUse() {
        CustomerRow row = row()
                .contact(new ContactDetails("+201000000001", true, null))
                .channels(ContactChannel.WHATSAPP, ContactChannel.EMAIL)
                .build();

        ContactRouteView whatsapp = route(mapper.toDetails(row), ContactChannel.WHATSAPP);

        assertThat(whatsapp.address()).isEqualTo("+201000000001");
        assertThat(whatsapp.usable()).isTrue();
        assertThat(whatsapp.rank()).isEqualTo(1);
        assertThat(whatsapp.blockedReason()).isNull();
        assertThat(mapper.toDetails(row).reachability().preferred()).isEqualTo(ContactChannel.WHATSAPP);
        assertThat(mapper.toDetails(row).reachability().reachableBeyondEmail()).isTrue();
    }

    @Test
    void aRankedChannelWithNoAddressSaysWhatIsMissingRatherThanDisappearing() {
        CustomerRow row = row()
                .contact(ContactDetails.empty())
                .channels(ContactChannel.SMS, ContactChannel.EMAIL)
                .build();

        ContactRouteView sms = route(mapper.toDetails(row), ContactChannel.SMS);

        assertThat(sms.allowed()).isTrue();
        assertThat(sms.address()).isNull();
        assertThat(sms.usable()).isFalse();
        assertThat(sms.blockedReason()).isEqualTo("no phone number on file");
        assertThat(mapper.toDetails(row).reachability().reachableBeyondEmail()).isFalse();
    }

    @Test
    void aChannelTheCustomerDeclinedIsStillListedSoTheScreenCanSaySo() {
        CustomerRow row = row().channels(ContactChannel.EMAIL).build();

        ContactRouteView whatsapp = route(mapper.toDetails(row), ContactChannel.WHATSAPP);

        assertThat(whatsapp.rank()).isNull();
        assertThat(whatsapp.allowed()).isFalse();
        assertThat(whatsapp.blockedReason()).isEqualTo("customer turned this channel off");
    }

    @Test
    void phoneIsRankableButNeverAutomatic() {
        CustomerRow row = row()
                .contact(ContactDetails.onOneNumber("+201000000001"))
                .channels(ContactChannel.PHONE, ContactChannel.EMAIL)
                .build();

        ContactRouteView phone = route(mapper.toDetails(row), ContactChannel.PHONE);

        assertThat(phone.rank()).isEqualTo(1);
        assertThat(phone.usable()).isTrue();
        assertThat(phone.automatic()).isFalse();
        // ranked first, but nothing automated may act on it — a reminder still goes out over email
        assertThat(permission(mapper.toDetails(row), MessageCategory.TRIP_REMINDERS).deliverOn())
                .containsExactly(ContactChannel.EMAIL);
    }

    // ── what may be sent ────────────────────────────────────────────────────────────────────────────

    @Test
    void aMarketingCategoryIsBlockedByTheConsentNotByTheSwitch() {
        CustomerRow row = row()
                .promotions(true)
                .consent(MarketingConsent.givenVia(ConsentSource.CHECKOUT).withdrawn())
                .build();

        MessagePermissionView promotions = permission(mapper.toDetails(row), MessageCategory.PROMOTIONS);

        assertThat(promotions.allowed()).isFalse();
        assertThat(promotions.blockedReason()).isEqualTo("no marketing consent");
        assertThat(promotions.deliverOn()).isEmpty();
        assertThat(promotions.marketing()).isTrue();
    }

    @Test
    void aServiceCategoryTurnedOffSaysTheCustomerDidIt() {
        CustomerRow row = row().tripReminders(false).build();

        MessagePermissionView reminders = permission(mapper.toDetails(row), MessageCategory.TRIP_REMINDERS);

        assertThat(reminders.allowed()).isFalse();
        assertThat(reminders.blockedReason()).isEqualTo("customer turned this off");
        assertThat(reminders.marketing()).isFalse();
    }

    @Test
    void bookingUpdatesAreMandatoryAndAlwaysAllowed() {
        MessagePermissionView updates = permission(mapper.toDetails(row().build()),
                MessageCategory.BOOKING_UPDATES);

        assertThat(updates.mandatory()).isTrue();
        assertThat(updates.allowed()).isTrue();
    }

    @Test
    void deliverOnSkipsChannelsWithNothingToDeliverTo() {
        CustomerRow row = row()
                .contact(ContactDetails.empty())
                .channels(ContactChannel.WHATSAPP, ContactChannel.SMS, ContactChannel.EMAIL)
                .build();

        // ranked WhatsApp and SMS, but neither has a number — only email can actually carry the message
        assertThat(permission(mapper.toDetails(row), MessageCategory.TRIP_REMINDERS).deliverOn())
                .containsExactly(ContactChannel.EMAIL);
    }

    // ── consent ─────────────────────────────────────────────────────────────────────────────────────

    @Test
    void aLegacyImportIsHonouredButFlaggedForReconfirmation() {
        CustomerRow row = row().consent(MarketingConsent.givenVia(ConsentSource.LEGACY_IMPORT)).build();

        CustomerDetailsView details = mapper.toDetails(row);

        assertThat(details.consent().state()).isEqualTo(MarketingState.GRANTED);
        assertThat(details.consent().granted()).isTrue();
        assertThat(details.consent().verified()).isFalse();
        assertThat(details.consent().needsReconfirmation()).isTrue();
        assertThat(codes(details.flags())).contains("UNVERIFIED_CONSENT");
    }

    @Test
    void neverAskedIsDistinctFromUnsubscribed() {
        assertThat(mapper.toDetails(row().consent(MarketingConsent.none()).build()).consent().state())
                .isEqualTo(MarketingState.NEVER_GIVEN);
        assertThat(mapper.toDetails(row()
                .consent(MarketingConsent.givenVia(ConsentSource.REGISTRATION).withdrawn()).build())
                .consent().state())
                .isEqualTo(MarketingState.WITHDRAWN);
    }

    // ── travel, completeness, flags ─────────────────────────────────────────────────────────────────

    @Test
    void onlyDeclaredActivitiesAreListed() {
        CustomerRow row = row()
                .travel(new TravelPreferences(SkillLevel.ADVANCED, SkillLevel.NONE, SkillLevel.NONE,
                        SkillLevel.NONE, "no nuts", null))
                .build();

        CustomerDetailsView details = mapper.toDetails(row);

        assertThat(details.travel().skills()).singleElement()
                .satisfies(skill -> {
                    assertThat(skill.activity()).isEqualTo(TravelActivity.DIVING);
                    assertThat(skill.level()).isEqualTo(SkillLevel.ADVANCED);
                    assertThat(skill.levelLabel()).isEqualTo("Advanced");
                });
        assertThat(details.travel().hasSupplierNotes()).isTrue();
        assertThat(codes(details.flags())).contains("SUPPLIER_NOTES");
    }

    @Test
    void completenessNamesWhatIsMissing() {
        CustomerRow row = row().lastName(null).birthdate(null).language(null).build();

        CustomerDetailsView details = mapper.toDetails(row);

        assertThat(details.completeness().missing())
                .containsExactly("Last name", "Birthdate", "Preferred language");
        assertThat(details.completeness().percent()).isEqualTo(57); // 4 of 7
        assertThat(codes(details.flags())).contains("INCOMPLETE_PROFILE");
    }

    @Test
    void aQuietCustomerIsDormantAndOneNeverSeenIsNot() {
        Instant longAgo = Instant.now().minus(200, ChronoUnit.DAYS);
        assertThat(mapper.toDetails(row().lastActiveAt(longAgo).build()).lifecycle().dormant()).isTrue();
        // no recorded activity is a profile that predates the field, not evidence the customer went quiet
        assertThat(mapper.toDetails(row().lastActiveAt(null).build()).lifecycle().dormant()).isFalse();
    }

    // ── the two views agree ─────────────────────────────────────────────────────────────────────────

    @Test
    void aRowAndTheScreenItOpensCarryTheSameBadgesAndTheSameVerdicts() {
        CustomerRow row = row()
                .contact(ContactDetails.empty())
                .consent(MarketingConsent.givenVia(ConsentSource.LEGACY_IMPORT))
                .lastActiveAt(Instant.now().minus(300, ChronoUnit.DAYS))
                .build();

        CustomerDetailsView details = mapper.toDetails(row);
        CustomerSummary summary = mapper.toSummary(row);

        assertThat(summary.flags()).isEqualTo(details.flags());
        assertThat(codes(summary.flags())).contains("UNVERIFIED_CONSENT", "NO_PHONE", "DORMANT");
        assertThat(summary.marketing()).isEqualTo(details.consent().state());
        assertThat(summary.marketingVerified()).isEqualTo(details.consent().verified());
        assertThat(summary.dormant()).isEqualTo(details.lifecycle().dormant());
        assertThat(summary.profileCompletion()).isEqualTo(details.completeness().percent());
        assertThat(summary.preferredChannel()).isEqualTo(details.reachability().preferred());
        assertThat(summary.reachableBeyondEmail()).isEqualTo(details.reachability().reachableBeyondEmail());
    }

    @Test
    void anEmailAccountCannotBeOfferedAnEmailChangeAndASocialOneCannotBeOfferedAPasswordReset() {
        assertThat(mapper.toDetails(row().signupSource(SignupSource.EMAIL).build()).account())
                .satisfies(account -> {
                    assertThat(account.emailIsSignIn()).isTrue();
                    assertThat(account.canResetPassword()).isTrue();
                    assertThat(account.social()).isFalse();
                });
        assertThat(mapper.toDetails(row().signupSource(SignupSource.GOOGLE).build()).account())
                .satisfies(account -> {
                    assertThat(account.social()).isTrue();
                    assertThat(account.canResetPassword()).isFalse();
                    assertThat(account.signIn().label()).isEqualTo("Google");
                });
        // an unrecorded source answers false to both rather than guessing
        assertThat(mapper.toDetails(row().signupSource(null).build()).account())
                .satisfies(account -> {
                    assertThat(account.signInMethodUnknown()).isTrue();
                    assertThat(account.canResetPassword()).isFalse();
                    assertThat(account.emailIsSignIn()).isFalse();
                    assertThat(account.signIn()).isNull();
                });
    }

    @Test
    void theDisplayNameAndInitialsSurviveASingleNameAccount() {
        CustomerSummary summary = mapper.toSummary(row().lastName(null).build());

        assertThat(summary.displayName()).isEqualTo("Ada");
        assertThat(summary.initials()).isEqualTo("A");
    }

    // ── helpers ─────────────────────────────────────────────────────────────────────────────────────

    private static ContactRouteView route(CustomerDetailsView details, ContactChannel channel) {
        return details.reachability().routes().stream()
                .filter(route -> route.channel() == channel)
                .findFirst()
                .orElseThrow(() -> new AssertionError("no route for " + channel));
    }

    private static MessagePermissionView permission(CustomerDetailsView details, MessageCategory category) {
        return details.messaging().permissions().stream()
                .filter(permission -> permission.category() == category)
                .findFirst()
                .orElseThrow(() -> new AssertionError("no permission for " + category));
    }

    private static List<String> codes(List<FlagView> flags) {
        return flags.stream().map(FlagView::code).toList();
    }

    private static RowBuilder row() {
        return new RowBuilder();
    }

    /** A fully-populated customer, so each test only states the one thing it is about. */
    private static final class RowBuilder {
        private String lastName = "Lovelace";
        private SignupSource signupSource = SignupSource.EMAIL;
        private ContactDetails contact = ContactDetails.onOneNumber("+201000000001");
        private List<ContactChannel> channels = List.of(ContactChannel.EMAIL);
        private boolean tripReminders = true;
        private boolean promotions;
        private MarketingConsent consent = MarketingConsent.none();
        private TravelPreferences travel = TravelPreferences.empty();
        private LocalDate birthdate = LocalDate.now().minusYears(36);
        private Language language = Language.ENGLISH;
        private Instant lastActiveAt = Instant.now();

        RowBuilder lastName(String lastName) {
            this.lastName = lastName;
            return this;
        }

        RowBuilder signupSource(SignupSource signupSource) {
            this.signupSource = signupSource;
            return this;
        }

        RowBuilder contact(ContactDetails contact) {
            this.contact = contact;
            return this;
        }

        RowBuilder channels(ContactChannel... channels) {
            this.channels = List.of(channels);
            return this;
        }

        RowBuilder tripReminders(boolean tripReminders) {
            this.tripReminders = tripReminders;
            return this;
        }

        RowBuilder promotions(boolean promotions) {
            this.promotions = promotions;
            return this;
        }

        RowBuilder consent(MarketingConsent consent) {
            this.consent = consent;
            return this;
        }

        RowBuilder travel(TravelPreferences travel) {
            this.travel = travel;
            return this;
        }

        RowBuilder birthdate(LocalDate birthdate) {
            this.birthdate = birthdate;
            return this;
        }

        RowBuilder language(Language language) {
            this.language = language;
            return this;
        }

        RowBuilder lastActiveAt(Instant lastActiveAt) {
            this.lastActiveAt = lastActiveAt;
            return this;
        }

        CustomerRow build() {
            CommunicationPreferences preferences = new CommunicationPreferences(
                    true, tripReminders, true, promotions, false, false, channels, consent);
            return new CustomerRow(UUID.randomUUID(), "ada@example.com", "Ada", lastName, signupSource,
                    contact, preferences, travel, "GB", birthdate, language, Currency.EUR,
                    lastActiveAt, Instant.now().minus(400, ChronoUnit.DAYS), Instant.parse("2026-09-01T12:34:56Z"));
        }
    }
}
