package com.example.demo.customer.internal.web.customer.views;

import com.example.demo.customer.ContactChannel;
import com.example.demo.customer.MessageCategory;
import com.example.demo.customer.internal.domain.profile.ConsentSource;
import com.example.demo.customer.internal.domain.profile.SkillLevel;
import com.example.demo.iam.SignupSource;
import com.example.demo.language.Language;
import com.example.demo.shared.domain.money.Currency;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Everything the storefront profile page renders, in one read — the shape behind
 * {@code GET /api/customer/profile}.
 *
 * <p>Grouped the way the page is: who they are, how to reach them, what they agreed to receive, what they
 * like doing, and what they are allowed to change. That last group is the point of this view — see
 * {@link CapabilitiesView}. Without it the frontend would have to re-derive "can this person change their
 * email?" from the signup source, and the two would drift the first time the rule moved.
 *
 * <p><strong>Nothing here is a secret.</strong> It is the caller's own profile and nothing else: no password
 * state, no tokens, no account lifecycle, no other customer's anything. The id is echoed so the client can
 * key its cache, not so it can be sent back — every write endpoint takes the customer from the session.
 *
 * <p>Nulls are meaningful and are <strong>not</strong> stripped from the JSON: a null {@code phone} means "we
 * never asked / they never gave one", which the page renders as an empty field to fill, and an absent key
 * would be indistinguishable from a field the backend forgot. Empty <em>collections</em> ship as {@code []}.
 */
public record CustomerProfileView(

        /** The account id — the same value as the {@code iam} user id. Echoed for cache keys only. */
        UUID id,

        IdentityView identity,
        ContactView contact,
        LocaleView locale,
        CommunicationsView communications,
        TravelView travel,
        CapabilitiesView capabilities,
        ActivityView activity) {

    /**
     * Who the customer is, as the account was registered — a copy the {@code customer} module keeps so a
     * profile page never has to call {@code iam}. {@code iam} remains the source of truth.
     *
     * @param lastName    null is legitimate — a single-name account, or a provider that never split the name.
     * @param displayName the two joined, or just the first name when there is no surname. Precomputed so
     *                    every client renders the same thing rather than each inventing its own join.
     * @param nationality ISO 3166-1 alpha-2, or null when not provided.
     */
    public record IdentityView(
            String email,
            String firstName,
            String lastName,
            String displayName,
            String nationality,
            LocalDate birthdate,
            /** How the account was created. Drives {@link CapabilitiesView}; shown as "Signed in with Google". */
            SignupSource signupSource) {
    }

    /**
     * How to reach them.
     *
     * @param whatsapp            the number to message on WhatsApp — resolved, so the client never has to
     *                            apply the same-as-phone rule itself. Null when there is none.
     * @param whatsappSameAsPhone whether that number simply follows {@code phone}. The page needs this to
     *                            render the checkbox in the state the customer left it in.
     */
    public record ContactView(
            String phone,
            String whatsapp,
            boolean whatsappSameAsPhone) {
    }

    /**
     * What they want to be dealt with in.
     *
     * @param language          their saved choice, or null when they never made one (the storefront then
     *                          follows the {@code lang} cookie / browser). Distinct from the language they
     *                          happen to be browsing in right now.
     * @param currency          their saved display currency, or null.
     * @param availableLanguages what the storefront currently offers — the exact set the language selector may
     *                          show. Sent with the profile so the page needs one request, not two, and so the
     *                          selector can never offer a language the change endpoint would reject.
     */
    public record LocaleView(
            Language language,
            Currency currency,
            List<Language> availableLanguages) {
    }

    /**
     * What they agreed to receive, and how.
     *
     * @param categories the categories currently allowed. Marketing ones appear only while a marketing
     *                   consent is standing, so this set is the truth a "you are subscribed to…" list should
     *                   render — not the individual switches, which cannot outrun the consent.
     * @param channels   how to reach them, in their own order — see {@link ChannelsView}.
     * @param marketing  the consent record behind the marketing categories.
     */
    public record CommunicationsView(
            Set<MessageCategory> categories,
            ChannelsView channels,
            MarketingConsentView marketing) {
    }

    /**
     * How to reach the customer, as <strong>one ranked list</strong>. Being in {@code ranked} means "you may
     * use this"; being first means "use this first". One list answers both questions, so the page cannot show
     * a preferred channel that is switched off — that contradiction used to be expressible and is now gone.
     *
     * <p>Render it as a reorderable list, not a checkbox group: dragging {@code WHATSAPP} to the top is how a
     * customer says "message me on WhatsApp before you email me".
     *
     * @param ranked      every channel they allow, in their order. {@code EMAIL} is always present and cannot
     *                    be removed — every account has an address and transactional mail rides it. Show it as
     *                    locked; a client that lets it be removed has nothing to send the change to.
     * @param preferred   the head of {@code ranked}, lifted out for a client that only wants the top choice.
     * @param dispatchable the subset an automated send may actually use — {@code ranked} minus {@code PHONE},
     *                    which only a person can use. Ranking {@code PHONE} first is still meaningful: it tells
     *                    an agent to call about a changed pickup rather than message.
     */
    public record ChannelsView(
            List<ContactChannel> ranked,
            ContactChannel preferred,
            List<ContactChannel> dispatchable) {
    }

    /**
     * Proof of permission to market to them, not just a flag — when it was given, through which action, and
     * when it was taken back.
     *
     * @param granted     whether marketing may be sent right now. This is what a toggle should bind to.
     * @param givenAt     when they agreed, or null if they never did.
     * @param source      the action that captured it, or null. {@code LEGACY_IMPORT} means the permission was
     *                    carried over from data that predates consent recording — honoured, but unverified.
     * @param withdrawnAt when they unsubscribed, or null. Kept after a withdrawal on purpose: proving somebody
     *                    was unsubscribed on time needs the date, not an empty column.
     */
    public record MarketingConsentView(
            boolean granted,
            Instant givenAt,
            ConsentSource source,
            Instant withdrawnAt) {
    }

    /**
     * What they like doing and what we must know before they do it.
     *
     * @param dietaryNotes       free text the supplier needs — allergies, halal, vegetarian.
     * @param accessibilityNotes free text about mobility or assistance needs.
     */
    public record TravelView(
            SkillLevel diveLevel,
            SkillLevel kitesurfLevel,
            SkillLevel surfLevel,
            SkillLevel freedivingLevel,
            String dietaryNotes,
            String accessibilityNotes) {
    }

    /**
     * What this customer is actually allowed to do — computed here so the page never re-derives it from
     * {@code signupSource} and drifts when the rule changes.
     *
     * @param canChangeEmail    true for a social account, false for an email + password one. An OAuth
     *                          account's stored address is a contact detail the customer may correct; an
     *                          email account's <em>is</em> their sign-in identifier, so changing it is an
     *                          account-security operation and not something this page offers.
     * @param canChangePassword only an email + password account has a password to change. Offering it on a
     *                          Google account sends people to a form that cannot work.
     * @param canUnsubscribe    whether there is a standing marketing consent to withdraw. False when they
     *                          never opted in or already unsubscribed — the button would do nothing.
     */
    public record CapabilitiesView(
            boolean canChangeEmail,
            boolean canChangePassword,
            boolean canUnsubscribe) {
    }

    /**
     * @param memberSince when the profile was created — "Customer since March 2026".
     * @param lastActiveAt when they were last seen.
     */
    public record ActivityView(Instant memberSince, Instant lastActiveAt) {
    }
}
