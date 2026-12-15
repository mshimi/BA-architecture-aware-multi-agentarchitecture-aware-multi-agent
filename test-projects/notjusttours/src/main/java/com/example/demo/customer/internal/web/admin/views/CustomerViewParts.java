package com.example.demo.customer.internal.web.admin.views;

import com.example.demo.customer.ContactChannel;
import com.example.demo.customer.MessageCategory;
import com.example.demo.customer.internal.domain.profile.MarketingState;
import com.example.demo.customer.internal.domain.profile.SkillLevel;
import com.example.demo.customer.internal.domain.profile.TravelActivity;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * The blocks the admin customer screens are built from.
 *
 * <p><strong>These are not the profile's columns.</strong> {@code CustomerProfile} stores a phone, a WhatsApp
 * flag, a ranked channel list and six opt-in booleans; an agent looking at that screen is asking four questions —
 * <em>who is this, how do I reach them right now, what am I allowed to send them, and what must the supplier
 * know</em> — and none of them is answered by a single column. Every block here answers one of those questions
 * with the combination already done, so the console never re-derives a rule the backend owns and then drifts from
 * it the first time the rule moves.
 *
 * <p>Three consequences worth stating, because they are what makes this shape different from the entity:
 * <ul>
 *   <li><strong>Reachability is one list, not three fields.</strong> {@link ContactRouteView} folds the address,
 *       the customer's permission and the system's ability to send into a single row per channel, with the reason
 *       spelled out when it is unusable. "WhatsApp, ranked first, no number on file" is a sentence the screen can
 *       print; {@code whatsappNumber = null} is not.</li>
 *   <li><strong>Permissions are the answer, not the switch.</strong> {@link MessagePermissionView} says whether
 *       a category may be sent <em>and on what</em>, with the marketing-consent gate already applied. The raw
 *       booleans are deliberately absent: a {@code promotions} flag that is true while consent is withdrawn is a
 *       state the aggregate forbids, and shipping the flag invites a console to render it anyway.</li>
 *   <li><strong>Nothing declared is omitted, not sent as a default.</strong> {@link TravelView#skills()} carries
 *       only activities the customer actually declared, rather than four {@code NONE}s the screen must filter.
 *       Free-text and addresses stay null — see {@link CustomerView} on why nulls are kept.</li>
 * </ul>
 *
 * <p>Enums ship as {@link Labelled} — the constant to branch on plus the words to print — wherever the console
 * would otherwise invent its own English for a backend constant.
 */
public interface CustomerViewParts {

    /**
     * A backend constant as a screen needs it: {@code code} is the stable value to branch on and key a
     * translation off, {@code label} is the ready-made English the console can print today. Both, because a
     * console that only gets the code writes its own wording and drifts, and one that only gets the label cannot
     * write a conditional.
     */
    record Labelled(String code, String label) {

        /** {@code null} in, {@code null} out — an unset enum stays absent rather than becoming a fake constant. */
        public static Labelled of(Enum<?> value, String label) {
            return value == null ? null : new Labelled(value.name(), label);
        }
    }

    // ── who this person is ──────────────────────────────────────────────────────────────────────────

    /**
     * The person, as a header renders them.
     *
     * @param displayName  the name to print — already joined, so every surface shows the same thing. Null only
     *                     when no name was ever recorded.
     * @param initials     one or two letters for the avatar placeholder, computed here so the console does not
     *                     re-split a name it was handed already joined. Null when there is no name.
     * @param firstName    kept beside {@link #displayName} for the surfaces that address somebody by first name.
     * @param lastName     null is legitimate — a single-name account, or a provider that never split the name.
     * @param email        the address on file. This is the travel-profile copy of the account address, so it can
     *                     legitimately differ from what {@code iam} holds for a social account.
     * @param nationality  ISO 3166-1 alpha-2, or null. Sent as the code rather than a country name on purpose:
     *                     the console already renders flags and localised names from codes, and resolving it here
     *                     would pull the {@code geography} module into this read for no gain.
     * @param birthdate    null when not provided.
     * @param age          years as of today, precomputed so a table can sort and filter on it without every
     *                     client implementing the leap-year edge itself. Null when there is no birthdate.
     */
    record PersonView(
            String displayName,
            String initials,
            String firstName,
            String lastName,
            String email,
            String nationality,
            LocalDate birthdate,
            Integer age) {
    }

    /**
     * The account behind the profile — what support can and cannot do for this person.
     *
     * <p>Framed as capabilities rather than as {@code signupSource}, for the same reason the customer-facing
     * profile view is: an agent needs to know whether "send them a password reset" is a real option, and deriving
     * that from the provider name in the console means the console owns a rule the backend enforces.
     *
     * @param id                  the account id — the {@code iam} user id, since a profile is 1:1 with an account.
     * @param signIn              how the account was created ({@code EMAIL}, {@code GOOGLE}, …), or null on a
     *                            profile that predates the field being recorded.
     * @param social              whether they sign in through a provider rather than a password.
     * @param emailIsSignIn       whether the address <em>is</em> the credential. When true, the address cannot be
     *                            corrected here at all — it is an account-security operation owned by {@code iam}.
     * @param canResetPassword    whether a password reset means anything for this account. False for a social
     *                            one: there is no password to reset, and offering it sends the customer to a form
     *                            that cannot work.
     * @param signInMethodUnknown true only for the legacy profiles with no recorded source. Both capabilities
     *                            above answer false in that case, and this flag is what tells the screen the
     *                            answer is "we do not know" rather than a firm no.
     */
    record AccountView(
            UUID id,
            Labelled signIn,
            boolean social,
            boolean emailIsSignIn,
            boolean canResetPassword,
            boolean signInMethodUnknown) {
    }

    // ── how to reach them ───────────────────────────────────────────────────────────────────────────

    /**
     * How this customer can be contacted right now — the block an agent looks at before picking up the phone.
     *
     * @param routes                every channel as a usable-or-not row, in the customer's own ranking with the
     *                              channels they did not rank appended. See {@link ContactRouteView}.
     * @param preferred             the channel they asked to be tried first. Never null — email is always ranked.
     * @param phone                 lifted out of {@link #routes} so a header can render a call button without
     *                              searching the list. Null when none is on file.
     * @param whatsapp              the number to message on WhatsApp, already resolved through the
     *                              same-as-phone rule so no client applies it again. Null when there is none.
     * @param whatsappSameAsPhone   whether that number simply follows {@link #phone}. Worth showing: an agent
     *                              correcting a phone number needs to know whether WhatsApp moves with it.
     * @param reachableBeyondEmail  whether any channel other than email is both permitted and has an address.
     *                              False means email is the only way in — the thing to notice before promising a
     *                              customer they will get an SMS.
     */
    record ReachabilityView(
            List<ContactRouteView> routes,
            ContactChannel preferred,
            String phone,
            String whatsapp,
            boolean whatsappSameAsPhone,
            boolean reachableBeyondEmail) {
    }

    /**
     * One concrete way to reach the customer, with the verdict already reached.
     *
     * <p>This is the block that most repays not mirroring the entity. Whether WhatsApp works for a given customer
     * depends on three things stored in three places — the ranked channel list (permission), the contact details
     * (an address to deliver to) and {@link ContactChannel#dispatchable()} (whether the system can send at all) —
     * and a console that recombined them would be reimplementing a domain rule in TypeScript. Here it is one row
     * with a boolean and, when the answer is no, the reason in words.
     *
     * @param channel       the channel this row is about.
     * @param label         its printable name ("WhatsApp", "Phone call").
     * @param address       what a message would be delivered to — the email, the phone, the WhatsApp number.
     *                      Null when nothing is on file for it.
     * @param rank          1-based position in the customer's ranking, or null when they did not rank it at all.
     *                      Rank 1 is {@link ReachabilityView#preferred()}.
     * @param allowed       whether the customer permits this channel — membership in their ranking.
     * @param automatic     whether the <em>system</em> can send on it unattended. False for {@code PHONE}: a call
     *                      is a person deciding to ring somebody. A channel can be ranked first and still not be
     *                      automatic, which is meaningful — it tells an agent to call rather than message.
     * @param usable        {@code allowed} and an address on file. The one boolean a button should bind to.
     * @param blockedReason why not, in words, when {@code usable} is false — "no number on file", "customer
     *                      turned this channel off". Null when usable. Present so the screen can say what to fix
     *                      instead of rendering a greyed-out button with no explanation.
     */
    record ContactRouteView(
            ContactChannel channel,
            String label,
            String address,
            Integer rank,
            boolean allowed,
            boolean automatic,
            boolean usable,
            String blockedReason) {
    }

    // ── what may be sent to them ────────────────────────────────────────────────────────────────────

    /**
     * What this customer may be sent, and on what.
     *
     * @param permissions      one row per {@link MessageCategory}, in a fixed order so the screen does not
     *                         reshuffle between customers.
     * @param allowedCount     how many categories are currently allowed — the number a summary badge shows.
     * @param marketingAllowed whether any marketing category may be sent at all. Equivalent to a standing
     *                         consent, restated here so a screen rendering this block does not need the consent
     *                         block to answer its own headline.
     */
    record MessagingView(
            List<MessagePermissionView> permissions,
            int allowedCount,
            boolean marketingAllowed) {
    }

    /**
     * Whether one kind of message may go out, with the marketing gate already applied.
     *
     * <p>The stored opt-in booleans are deliberately <strong>not</strong> here. The aggregate forbids a marketing
     * flag being on without a standing consent, so a flag and a consent can never legitimately disagree — but
     * shipping both invites a console to render the flag and tell a customer they are subscribed to something
     * that will never be sent. One answer, computed on the side that owns the rule.
     *
     * @param category      the kind of message.
     * @param label         its printable name.
     * @param description   one line of what it actually is, for the tooltip — an agent should not have to guess
     *                      what {@code ABANDONED_CART} sends.
     * @param marketing     whether it needs a recorded consent. False for messages about a trip already bought.
     * @param mandatory     whether it can be switched off at all. True only for booking updates: "your trip
     *                      tomorrow is cancelled" is the agency performing the contract, not something to opt out
     *                      of. The screen should render it as locked, not as a toggle that is merely on.
     * @param allowed       whether it may be sent right now.
     * @param deliverOn     the channels it would actually go out on, in the customer's order — the ranking minus
     *                      the ones with no address and minus {@code PHONE}. Empty when {@code allowed} is false.
     *                      This is what a "what happens if I trigger this" preview reads.
     * @param blockedReason why not, in words, when {@code allowed} is false — "no marketing consent", "customer
     *                      turned this off". Null when allowed.
     */
    record MessagePermissionView(
            MessageCategory category,
            String label,
            String description,
            boolean marketing,
            boolean mandatory,
            boolean allowed,
            List<ContactChannel> deliverOn,
            String blockedReason) {
    }

    /**
     * The marketing permission as compliance reads it — the proof, not the flag.
     *
     * <p>A boolean answers "may we email them today". It cannot answer "on what basis were you emailing them last
     * March", which is the question a complaint or an audit actually asks, so the moment, the action behind it
     * and the withdrawal all travel with the state.
     *
     * @param state                where they stand. Three values, not two: never-asked and unsubscribed are
     *                             different facts, and a re-engagement campaign must be able to tell them apart.
     * @param label                the printable form of {@code state}.
     * @param granted              whether marketing may be sent right now. What a toggle binds to.
     * @param verified             whether the permission rests on real evidence of the customer's choice. False
     *                             for a standing consent carried over from legacy data — honoured, not proven.
     * @param basis                the action that captured it, or null when there was never one.
     * @param givenAt              when they agreed, or null.
     * @param withdrawnAt          when they unsubscribed, or null. Kept after a withdrawal on purpose: proving
     *                             somebody was unsubscribed on time needs the date, not an empty column.
     * @param needsReconfirmation  granted but unverified — the rows worth re-asking rather than trusting forever.
     *                             Precomputed because it is a compliance rule, not a screen preference.
     */
    record ConsentView(
            MarketingState state,
            String label,
            boolean granted,
            boolean verified,
            Labelled basis,
            Instant givenAt,
            Instant withdrawnAt,
            boolean needsReconfirmation) {
    }

    // ── what they want, and what the supplier must know ─────────────────────────────────────────────

    /**
     * What the customer chose to be dealt with in.
     *
     * @param language        their saved choice, or null when they never made one. Distinct from whatever
     *                        language they happen to be browsing in.
     * @param currency        their saved display currency, or null.
     * @param explicitChoice  whether either was actually chosen. False means the storefront is following the
     *                        browser, which changes how an agent reads "their language is English".
     */
    record LocalePreferenceView(
            LanguageView language,
            CurrencyView currency,
            boolean explicitChoice) {
    }

    /**
     * @param code        the IETF tag ({@code de}).
     * @param name        the English name, for an admin console running in English.
     * @param nativeName  the endonym ({@code Deutsch}), which is what a language picker should show.
     */
    record LanguageView(String code, String name, String nativeName) {
    }

    /** @param symbol the display symbol ({@code €}), so a console renders amounts without its own lookup table. */
    record CurrencyView(String code, String symbol) {
    }

    /**
     * What they do, and what somebody taking them out has to know.
     *
     * @param skills            only the activities they actually declared — an undeclared one is omitted, not
     *                          sent as {@code NONE}. Empty when they declared nothing, which the screen should
     *                          render as "not stated" rather than as four beginner-level blanks.
     * @param dietaryNotes      free text — allergies, halal, vegetarian. Null when none.
     * @param accessibilityNotes free text about mobility or assistance needs. Null when none.
     * @param hasSupplierNotes  whether either note is present. The one flag ops must not miss: it is what turns
     *                          into "tell the boat about the wheelchair" on the day, and a screen should be able
     *                          to badge it without reading two free-text fields.
     */
    record TravelView(
            List<SkillView> skills,
            String dietaryNotes,
            String accessibilityNotes,
            boolean hasSupplierNotes) {
    }

    /**
     * One declared proficiency.
     *
     * @param activity      which activity, as a customer would name it.
     * @param activityLabel its printable name.
     * @param level         the declared level — never {@code NONE} here; undeclared activities are simply absent.
     * @param levelLabel    the printable level.
     */
    record SkillView(
            TravelActivity activity,
            String activityLabel,
            SkillLevel level,
            String levelLabel) {
    }

    // ── how they are doing over time ────────────────────────────────────────────────────────────────

    /**
     * The customer's lifecycle, in the terms a list sorts and filters by.
     *
     * @param memberSince          when the profile was created — "customer since March 2026".
     * @param tenureDays           whole days since. Precomputed so a table can sort on it without every client
     *                             doing its own date arithmetic against its own clock.
     * @param lastActiveAt         when they were last seen. Null on a profile that has never recorded activity.
     * @param daysSinceLastActive  whole days since, or null when never active.
     * @param dormant              whether they are past the inactivity threshold the back office works to.
     *                             A single derived flag so the threshold lives in one place instead of being
     *                             re-picked by each screen that wants to grey a row out.
     */
    record LifecycleView(
            Instant memberSince,
            Instant updatedAt,
            Integer tenureDays,
            Instant lastActiveAt,
            Integer daysSinceLastActive,
            boolean dormant) {
    }

    /**
     * How much of the profile is actually filled in.
     *
     * <p>Its own block because an admin acts on it — an incomplete profile is a customer to chase for a phone
     * number, not a rendering detail. Sent as both a number to show and the list of what is missing to act on.
     *
     * @param percent  0–100, over the fields the back office considers worth having.
     * @param missing  the printable names of the fields with nothing in them, in the order the screen should
     *                 prompt for them. Empty when the profile is complete.
     */
    record CompletenessView(int percent, List<String> missing) {
    }

    /**
     * Something about this customer worth noticing at a glance.
     *
     * <p>A list rather than a fixed set of booleans: a row of badges is what the screen renders, new flags should
     * not change the shape of the response, and a console that receives an unknown code can still print its
     * label. Ordered most severe first.
     *
     * @param code     the stable identifier to branch on ({@code UNVERIFIED_CONSENT}, {@code NO_PHONE},
     *                 {@code DORMANT}, {@code SUPPLIER_NOTES}, {@code INCOMPLETE_PROFILE}).
     * @param label    the printable badge text.
     * @param severity how loudly to render it.
     */
    record FlagView(String code, String label, Severity severity) {

        /** {@code INFO} is worth showing; {@code WARNING} is worth acting on. */
        public enum Severity {
            INFO,
            WARNING
        }
    }
}
