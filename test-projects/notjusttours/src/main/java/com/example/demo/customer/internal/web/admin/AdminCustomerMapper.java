package com.example.demo.customer.internal.web.admin;

import com.example.demo.customer.ContactChannel;
import com.example.demo.customer.MessageCategory;
import com.example.demo.customer.internal.domain.profile.CommunicationPreferences;
import com.example.demo.customer.internal.domain.profile.ConsentSource;
import com.example.demo.customer.internal.domain.profile.ContactDetails;
import com.example.demo.customer.internal.domain.profile.MarketingConsent;
import com.example.demo.customer.internal.domain.profile.MarketingState;
import com.example.demo.customer.internal.domain.profile.TravelActivity;
import com.example.demo.customer.internal.domain.profile.TravelPreferences;
import com.example.demo.customer.internal.queries.views.CustomerRow;
import com.example.demo.customer.internal.web.admin.views.CustomerView.CustomerDetailsView;
import com.example.demo.customer.internal.web.admin.views.CustomerView.CustomerSummary;
import com.example.demo.customer.internal.web.admin.views.CustomerViewParts.AccountView;
import com.example.demo.customer.internal.web.admin.views.CustomerViewParts.CompletenessView;
import com.example.demo.customer.internal.web.admin.views.CustomerViewParts.ConsentView;
import com.example.demo.customer.internal.web.admin.views.CustomerViewParts.ContactRouteView;
import com.example.demo.customer.internal.web.admin.views.CustomerViewParts.CurrencyView;
import com.example.demo.customer.internal.web.admin.views.CustomerViewParts.FlagView;
import com.example.demo.customer.internal.web.admin.views.CustomerViewParts.FlagView.Severity;
import com.example.demo.customer.internal.web.admin.views.CustomerViewParts.Labelled;
import com.example.demo.customer.internal.web.admin.views.CustomerViewParts.LanguageView;
import com.example.demo.customer.internal.web.admin.views.CustomerViewParts.LifecycleView;
import com.example.demo.customer.internal.web.admin.views.CustomerViewParts.LocalePreferenceView;
import com.example.demo.customer.internal.web.admin.views.CustomerViewParts.MessagePermissionView;
import com.example.demo.customer.internal.web.admin.views.CustomerViewParts.MessagingView;
import com.example.demo.customer.internal.web.admin.views.CustomerViewParts.PersonView;
import com.example.demo.customer.internal.web.admin.views.CustomerViewParts.ReachabilityView;
import com.example.demo.customer.internal.web.admin.views.CustomerViewParts.SkillView;
import com.example.demo.customer.internal.web.admin.views.CustomerViewParts.TravelView;
import com.example.demo.iam.SignupSource;
import com.example.demo.language.Language;
import com.example.demo.shared.Page;
import com.example.demo.shared.domain.money.Currency;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Period;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;
import org.springframework.stereotype.Component;

/**
 * Turns a {@link CustomerRow} into what the admin console renders — and it is the <strong>only</strong> place
 * those derivations happen.
 *
 * <p>Both views come from here, from the same row and the same helpers, which is what makes the promise in
 * {@code CustomerView} true: a badge on a list row and the badge on the screen it opens are literally the same
 * computation, so they cannot disagree. The detail screen adds blocks; it never re-answers a question the row
 * already answered differently.
 *
 * <p>Everything here is derived rather than copied, and each one is a rule that would otherwise land in the
 * frontend: whether a channel is actually usable, whether a category may be sent and on what, whether a consent
 * is worth trusting, how complete a profile is, how long somebody has been quiet. A console that re-derived any
 * of them would drift the first time the rule moved — silently, and in the direction of telling an agent
 * something untrue about a customer.
 *
 * <p>A missing part degrades to an empty value object rather than failing the read: a profile written before a
 * block existed should still render, and {@link ContactDetails#empty()} answers every question the same way a
 * customer who has given nothing would.
 */
@Component
class AdminCustomerMapper {

    /**
     * How long a customer may be quiet before the back office treats them as dormant. One constant, so every
     * screen greys the same rows instead of each picking its own threshold.
     */
    static final int DORMANT_AFTER_DAYS = 180;

    /**
     * The fields the back office chases a customer for, and the definition of "complete".
     *
     * <p>Deliberately not every column: notes, skills and currency are things a customer may simply not have,
     * whereas a missing phone number or nationality is work for somebody. {@code AdminCustomerJooqRepository}'s
     * {@code COMPLETENESS} expression mirrors this list so the database can sort by it — change both together.
     */
    private static final List<Field> COMPLETENESS_FIELDS = List.of(
            new Field("First name", row -> row.firstName() != null),
            new Field("Last name", row -> row.lastName() != null),
            new Field("Email", row -> row.email() != null),
            new Field("Phone", row -> contact(row).hasPhone()),
            new Field("Nationality", row -> row.nationality() != null),
            new Field("Birthdate", row -> row.birthdate() != null),
            new Field("Preferred language", row -> row.preferredLanguage() != null));

    private record Field(String label, Predicate<CustomerRow> present) {
    }

    // ── the two views ───────────────────────────────────────────────────────────────────────────────

    /** One customer in full — the single-customer screen. */
    CustomerDetailsView toDetails(CustomerRow row) {
        CompletenessView completeness = completeness(row);
        ConsentView consent = consent(row);
        TravelView travel = travel(row);
        LifecycleView lifecycle = lifecycle(row);
        return new CustomerDetailsView(
                account(row),
                person(row),
                reachability(row),
                messaging(row),
                consent,
                locale(row),
                travel,
                lifecycle,
                completeness,
                flags(row, consent, travel, lifecycle, completeness));
    }

    /** One customer as a list row. Every derived value is the one the detail screen would show. */
    CustomerSummary toSummary(CustomerRow row) {
        CompletenessView completeness = completeness(row);
        ConsentView consent = consent(row);
        TravelView travel = travel(row);
        LifecycleView lifecycle = lifecycle(row);
        ReachabilityView reachability = reachability(row);
        CommunicationPreferences preferences = communications(row);
        return new CustomerSummary(
                row.userId(),
                row.displayName(),
                initials(row),
                row.email(),
                contact(row).phone(),
                row.nationality(),
                age(row),
                signIn(row.signupSource()),
                row.preferredLanguage() == null ? null : row.preferredLanguage().code(),
                row.preferredCurrency() == null ? null : row.preferredCurrency().code(),
                reachability.preferred(),
                reachability.reachableBeyondEmail(),
                consent.state(),
                consent.verified(),
                preferences.allowedCategories().size(),
                row.createdAt(),
                row.lastActiveAt(),
                lifecycle.daysSinceLastActive(),
                lifecycle.dormant(),
                completeness.percent(),
                flags(row, consent, travel, lifecycle, completeness));
    }

    /** The page of rows as a page of list rows, paging metadata untouched. */
    Page<CustomerSummary> toPage(Page<CustomerRow> page) {
        return new Page<>(page.items().stream().map(this::toSummary).toList(),
                page.page(), page.size(), page.total());
    }

    // ── who they are ────────────────────────────────────────────────────────────────────────────────

    private static AccountView account(CustomerRow row) {
        SignupSource source = row.signupSource();
        boolean social = source != null && source != SignupSource.EMAIL;
        boolean emailIsSignIn = source == SignupSource.EMAIL;
        // an unknown source answers false to both: guessing wrong sends an agent to an operation that cannot work
        return new AccountView(row.userId(), signIn(source), social, emailIsSignIn, emailIsSignIn, source == null);
    }

    private static Labelled signIn(SignupSource source) {
        return Labelled.of(source, source == null ? null : switch (source) {
            case EMAIL -> "Email and password";
            case GOOGLE -> "Google";
            case APPLE -> "Apple";
            case FACEBOOK -> "Facebook";
        });
    }

    private static PersonView person(CustomerRow row) {
        return new PersonView(row.displayName(), initials(row), row.firstName(), row.lastName(), row.email(),
                row.nationality(), row.birthdate(), age(row));
    }

    /** One or two letters for the avatar placeholder, or null when there is no name to take them from. */
    private static String initials(CustomerRow row) {
        String first = firstLetter(row.firstName());
        String last = firstLetter(row.lastName());
        String initials = (first == null ? "" : first) + (last == null ? "" : last);
        return initials.isEmpty() ? null : initials;
    }

    private static String firstLetter(String name) {
        if (name == null || name.isBlank()) {
            return null;
        }
        return name.strip().substring(0, 1).toUpperCase(Locale.ROOT);
    }

    private static Integer age(CustomerRow row) {
        return row.birthdate() == null ? null : Period.between(row.birthdate(), LocalDate.now()).getYears();
    }

    // ── how to reach them ───────────────────────────────────────────────────────────────────────────

    /**
     * Every channel as a usable-or-not row: the customer's ranking first, in their order, then the ones they did
     * not rank. A channel they turned off still appears — the screen has to be able to say "they declined SMS",
     * which an omitted row cannot.
     */
    private static ReachabilityView reachability(CustomerRow row) {
        ContactDetails contact = contact(row);
        List<ContactChannel> ranked = communications(row).channels();

        List<ContactRouteView> routes = new ArrayList<>();
        for (int i = 0; i < ranked.size(); i++) {
            routes.add(route(ranked.get(i), i + 1, true, row, contact));
        }
        for (ContactChannel channel : ContactChannel.values()) {
            if (!ranked.contains(channel)) {
                routes.add(route(channel, null, false, row, contact));
            }
        }
        boolean beyondEmail = routes.stream()
                .anyMatch(route -> route.channel() != ContactChannel.EMAIL && route.usable());
        return new ReachabilityView(List.copyOf(routes), ranked.get(0), contact.phone(), contact.whatsapp(),
                contact.whatsappSameAsPhone(), beyondEmail);
    }

    private static ContactRouteView route(ContactChannel channel, Integer rank, boolean allowed, CustomerRow row,
            ContactDetails contact) {
        String address = address(channel, row, contact);
        boolean usable = allowed && address != null;
        String blocked = usable ? null
                : !allowed ? "customer turned this channel off" : missingAddress(channel);
        return new ContactRouteView(channel, channel.displayName(), address, rank, allowed, channel.dispatchable(),
                usable, blocked);
    }

    /**
     * What a message on this channel would be delivered to.
     *
     * <p>Email comes from the row rather than being assumed present. {@link ContactDetails#canReachOn} answers
     * true for email unconditionally — correct as a domain rule, since no account exists without an address —
     * but a legacy profile can have a null copy of it, and claiming a route we cannot address is worse than
     * showing the gap.
     */
    private static String address(ContactChannel channel, CustomerRow row, ContactDetails contact) {
        return switch (channel) {
            case EMAIL -> row.email();
            case SMS, PHONE -> contact.phone();
            case WHATSAPP -> contact.whatsapp();
        };
    }

    private static String missingAddress(ContactChannel channel) {
        return switch (channel) {
            case EMAIL -> "no email address on file";
            case SMS, PHONE -> "no phone number on file";
            case WHATSAPP -> "no WhatsApp number on file";
        };
    }

    // ── what may be sent ────────────────────────────────────────────────────────────────────────────

    private static MessagingView messaging(CustomerRow row) {
        CommunicationPreferences preferences = communications(row);
        ContactDetails contact = contact(row);
        boolean standing = preferences.marketingConsent().standing();

        List<MessagePermissionView> permissions = Arrays.stream(MessageCategory.values())
                .map(category -> permission(category, preferences, standing, row, contact))
                .toList();
        return new MessagingView(permissions, preferences.allowedCategories().size(),
                standing && permissions.stream().anyMatch(p -> p.marketing() && p.allowed()));
    }

    private static MessagePermissionView permission(MessageCategory category, CommunicationPreferences preferences,
            boolean standing, CustomerRow row, ContactDetails contact) {
        boolean allowed = preferences.allows(category);
        // where it would actually land: their ranking, minus what nothing can send on, minus what has no address
        List<ContactChannel> deliverOn = allowed
                ? preferences.dispatchableChannels().stream()
                        .filter(channel -> address(channel, row, contact) != null)
                        .toList()
                : List.of();
        String blocked = allowed ? null
                : category.consentRequired() && !standing ? "no marketing consent" : "customer turned this off";
        return new MessagePermissionView(category, label(category), description(category), category.consentRequired(),
                category == MessageCategory.BOOKING_UPDATES, allowed, deliverOn, blocked);
    }

    /**
     * The printable name of a category.
     *
     * <p>Written here rather than on {@link MessageCategory} because that enum is this module's published API —
     * {@code notification} reads it — and an admin console's wording is not something to freeze into a
     * cross-module contract.
     */
    private static String label(MessageCategory category) {
        return switch (category) {
            case BOOKING_UPDATES -> "Booking updates";
            case TRIP_REMINDERS -> "Trip reminders";
            case REVIEW_REQUESTS -> "Review requests";
            case PROMOTIONS -> "Promotions";
            case NEWSLETTER -> "Newsletter";
            case ABANDONED_CART -> "Abandoned cart";
        };
    }

    private static String description(MessageCategory category) {
        return switch (category) {
            case BOOKING_UPDATES -> "Confirmation, reschedule and cancellation — the booking itself changed.";
            case TRIP_REMINDERS -> "The day-before reminder with the pickup time.";
            case REVIEW_REQUESTS -> "The post-trip follow-up asking how it went.";
            case PROMOTIONS -> "Offers and discounts.";
            case NEWSLETTER -> "The regular round-up of what is new in the destination.";
            case ABANDONED_CART -> "A nudge when an excursion is left in the cart.";
        };
    }

    private static ConsentView consent(CustomerRow row) {
        MarketingConsent consent = communications(row).marketingConsent();
        MarketingState state = MarketingState.of(consent);
        ConsentSource source = consent.source();
        return new ConsentView(state, state.displayName(), consent.standing(), consent.verified(),
                Labelled.of(source, source == null ? null : source.displayName()),
                consent.givenAt(), consent.withdrawnAt(), consent.standing() && !consent.verified());
    }

    // ── what they want, and what the supplier must know ─────────────────────────────────────────────

    private static LocalePreferenceView locale(CustomerRow row) {
        Language language = row.preferredLanguage();
        Currency currency = row.preferredCurrency();
        return new LocalePreferenceView(
                language == null ? null
                        : new LanguageView(language.code(), language.nameEnglish(), language.nameNative()),
                currency == null ? null : new CurrencyView(currency.code(), currency.symbol()),
                language != null || currency != null);
    }

    /** Only the activities actually declared — an undeclared one is omitted, never sent as {@code NONE}. */
    private static TravelView travel(CustomerRow row) {
        TravelPreferences preferences = row.travel() == null ? TravelPreferences.empty() : row.travel();
        List<SkillView> skills = Arrays.stream(TravelActivity.values())
                .filter(activity -> activity.declaredIn(preferences))
                .map(activity -> new SkillView(activity, activity.displayName(),
                        activity.levelIn(preferences), activity.levelIn(preferences).displayName()))
                .toList();
        boolean notes = preferences.dietaryNotes() != null || preferences.accessibilityNotes() != null;
        return new TravelView(skills, preferences.dietaryNotes(), preferences.accessibilityNotes(), notes);
    }

    // ── lifecycle, completeness, flags ──────────────────────────────────────────────────────────────

    private static LifecycleView lifecycle(CustomerRow row) {
        Instant now = Instant.now();
        Integer tenure = row.createdAt() == null ? null : days(row.createdAt(), now);
        Integer sinceActive = row.lastActiveAt() == null ? null : days(row.lastActiveAt(), now);
        // never-active reads as "not dormant": the profile predates activity being recorded, which is not
        // evidence the customer went quiet, and badging it would send an agent chasing somebody for no reason
        boolean dormant = sinceActive != null && sinceActive >= DORMANT_AFTER_DAYS;
        return new LifecycleView(row.createdAt(), row.updatedAt(), tenure, row.lastActiveAt(), sinceActive, dormant);
    }

    private static Integer days(Instant from, Instant to) {
        return (int) ChronoUnit.DAYS.between(from, to);
    }

    private static CompletenessView completeness(CustomerRow row) {
        List<String> missing = COMPLETENESS_FIELDS.stream()
                .filter(field -> !field.present().test(row))
                .map(Field::label)
                .toList();
        int filled = COMPLETENESS_FIELDS.size() - missing.size();
        return new CompletenessView(Math.round(filled * 100f / COMPLETENESS_FIELDS.size()), missing);
    }

    /**
     * What is worth noticing about this customer, warnings before information.
     *
     * <p>Both a warning is something somebody should act on: a consent we cannot evidence is a compliance risk,
     * and a customer with no number is one an agent cannot reach when a pickup changes. The rest is context.
     */
    private static List<FlagView> flags(CustomerRow row, ConsentView consent, TravelView travel,
            LifecycleView lifecycle, CompletenessView completeness) {
        List<FlagView> flags = new ArrayList<>();
        if (consent.needsReconfirmation()) {
            flags.add(new FlagView("UNVERIFIED_CONSENT", "Consent unverified", Severity.WARNING));
        }
        if (!contact(row).hasPhone()) {
            flags.add(new FlagView("NO_PHONE", "No phone number", Severity.WARNING));
        }
        if (travel.hasSupplierNotes()) {
            flags.add(new FlagView("SUPPLIER_NOTES", "Supplier notes", Severity.INFO));
        }
        if (lifecycle.dormant()) {
            flags.add(new FlagView("DORMANT", "Dormant", Severity.INFO));
        }
        if (completeness.percent() < 100) {
            flags.add(new FlagView("INCOMPLETE_PROFILE", "Profile " + completeness.percent() + "% complete",
                    Severity.INFO));
        }
        return List.copyOf(flags);
    }

    // ── null-safe access to the row's value objects ─────────────────────────────────────────────────

    private static ContactDetails contact(CustomerRow row) {
        return row.contact() == null ? ContactDetails.empty() : row.contact();
    }

    private static CommunicationPreferences communications(CustomerRow row) {
        return row.communications() == null ? CommunicationPreferences.defaults() : row.communications();
    }
}
