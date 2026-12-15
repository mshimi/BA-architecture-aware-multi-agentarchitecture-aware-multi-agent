package com.example.demo.customer.internal.web.customer;

import com.example.demo.customer.ContactChannel;
import com.example.demo.customer.internal.domain.profile.CommunicationPreferences;
import com.example.demo.customer.internal.domain.profile.ContactDetails;
import com.example.demo.customer.internal.domain.profile.CustomerProfile;
import com.example.demo.customer.internal.domain.profile.MarketingConsent;
import com.example.demo.customer.internal.domain.profile.TravelPreferences;
import com.example.demo.customer.internal.external.LanguageGateway;
import com.example.demo.customer.internal.web.customer.views.CustomerProfileView;
import com.example.demo.customer.internal.web.customer.views.CustomerProfileView.ActivityView;
import com.example.demo.customer.internal.web.customer.views.CustomerProfileView.CapabilitiesView;
import com.example.demo.customer.internal.web.customer.views.CustomerProfileView.ChannelsView;
import com.example.demo.customer.internal.web.customer.views.CustomerProfileView.CommunicationsView;
import com.example.demo.customer.internal.web.customer.views.CustomerProfileView.ContactView;
import com.example.demo.customer.internal.web.customer.views.CustomerProfileView.IdentityView;
import com.example.demo.customer.internal.web.customer.views.CustomerProfileView.LocaleView;
import com.example.demo.customer.internal.web.customer.views.CustomerProfileView.MarketingConsentView;
import com.example.demo.customer.internal.web.customer.views.CustomerProfileView.TravelView;
import com.example.demo.iam.SignupSource;
import com.example.demo.language.Language;
import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Assembles the profile page's one read from the aggregate, plus the languages the storefront currently
 * offers.
 *
 * <p>Everything derived is derived <strong>here</strong> rather than on the client: the display name, the
 * dispatchable channel subset, and above all {@link CapabilitiesView}. A frontend that re-derived "may this
 * customer change their email?" from the signup source would silently diverge the first time the rule moved,
 * and the divergence would show up as a form that 400s rather than a button that is missing.
 *
 * <p>A missing part degrades to null rather than failing the page — a profile mid-migration with no contact
 * block should still render.
 */
@Component
class CustomerProfileMapper {

    private final LanguageGateway languages;

    CustomerProfileMapper(LanguageGateway languages) {
        this.languages = languages;
    }

    CustomerProfileView toView(CustomerProfile profile) {
        CommunicationPreferences communications = profile.communications();
        return new CustomerProfileView(
                profile.userId(),
                identity(profile),
                contact(profile.contact()),
                locale(profile),
                communications(communications, profile.contact()),
                travel(profile.travel()),
                capabilities(profile.signupSource(), communications),
                new ActivityView(profile.createdAt(), profile.lastActiveAt()));
    }

    private static IdentityView identity(CustomerProfile profile) {
        return new IdentityView(
                profile.email(),
                profile.firstName(),
                profile.lastName(),
                profile.displayName(),
                profile.nationality(),
                profile.birthdate(),
                profile.signupSource());
    }

    private static ContactView contact(ContactDetails contact) {
        if (contact == null) {
            return new ContactView(null, null, false);
        }
        return new ContactView(contact.phone(), contact.whatsapp(), contact.whatsappSameAsPhone());
    }

    /**
     * The saved locale plus the languages the selector may offer — sorted by name so the list is stable
     * between requests rather than following whatever order the language module's cache happened to hold.
     */
    private LocaleView locale(CustomerProfile profile) {
        List<Language> available = languages.webLanguages().stream()
                .sorted(Comparator.comparing(Language::nameNative))
                .toList();
        return new LocaleView(profile.preferredLanguage(), profile.preferredCurrency(), available);
    }

    private static CommunicationsView communications(CommunicationPreferences preferences, ContactDetails contact) {
        if (preferences == null) {
            return new CommunicationsView(java.util.Set.of(),
                    new ChannelsView(List.of(ContactChannel.EMAIL), ContactChannel.EMAIL,
                            List.of(ContactChannel.EMAIL)),
                    new MarketingConsentView(false, null, null, null));
        }
        return new CommunicationsView(
                preferences.allowedCategories(),
                channels(preferences),
                marketing(preferences.marketingConsent()));
    }

    /**
     * The ranked list as stored, the head lifted out, and the subset an automated send may use. All three come
     * from the one list, so they cannot disagree — which is the whole reason the old preferred-channel field
     * and the opt-in booleans were collapsed into it.
     *
     * <p>Note what is deliberately <em>not</em> filtered: a channel the customer ranked but has no address for
     * (WhatsApp with no number) still appears. Hiding it would make the page silently forget a choice they
     * made; showing it lets the page ask for the missing number.
     */
    private static ChannelsView channels(CommunicationPreferences preferences) {
        return new ChannelsView(
                preferences.channels(),
                preferences.preferredChannel(),
                preferences.dispatchableChannels());
    }

    private static MarketingConsentView marketing(MarketingConsent consent) {
        if (consent == null) {
            return new MarketingConsentView(false, null, null, null);
        }
        return new MarketingConsentView(
                consent.standing(), consent.givenAt(), consent.source(), consent.withdrawnAt());
    }

    private static TravelView travel(TravelPreferences travel) {
        if (travel == null) {
            return new TravelView(null, null, null, null, null, null);
        }
        return new TravelView(
                travel.diveLevel(), travel.kitesurfLevel(), travel.surfLevel(), travel.freedivingLevel(),
                travel.dietaryNotes(), travel.accessibilityNotes());
    }

    /**
     * What this customer may actually do.
     *
     * <p>An <strong>unknown</strong> signup source (null — only on a profile that predates it being recorded)
     * answers {@code false} to both account questions. Neither is a safe default to guess: offering a password
     * change to an OAuth account sends somebody to a form that cannot work, and offering an email change where
     * the address might be the sign-in identifier is worse. "We do not know" is better shown as "not available
     * here" than as a broken form.
     */
    private static CapabilitiesView capabilities(SignupSource source, CommunicationPreferences preferences) {
        boolean social = source != null && source != SignupSource.EMAIL;
        boolean emailAccount = source == SignupSource.EMAIL;
        boolean unsubscribable = preferences != null && preferences.marketingConsent().standing();
        return new CapabilitiesView(social, emailAccount, unsubscribable);
    }
}
