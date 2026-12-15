package com.example.demo.content.internal.domain.pages.privacypage;

import com.example.demo.content.internal.domain.pages.Clause;
import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.language.Language;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * The body of the privacy policy — the ordered {@link Clause}s, structured around the GDPR's Art. 13–14 disclosure
 * duties. Stable {@link #key()} is {@code "privacyClauses"}; each clause hides independently.
 *
 * <p>Unlike the terms, this document is <strong>checkable against the code</strong>: it states what is collected, who
 * receives it and how long it is kept, and the schema either agrees or it does not. It did not. The rewrite of
 * 2026-08-13 corrected claims the system contradicted — a stored IP address that is never stored, a Marketing cookie
 * category that {@code ConsentCategory} does not have, an unsubscribe link in emails that carry none, deletion jobs
 * that do not exist — and disclosed four things it processed silently: identity-document answers on booking forms,
 * support attachments, nationality and date of birth on the profile, and {@code analytics.ExcursionVisit}. Every
 * factual sentence below should be traceable to code; if one stops being true, it is a bug in this file.
 *
 * <p>English is the <strong>authoritative</strong> version and the bodies below are the English ones. Each of the
 * other eleven languages is a {@code PrivacyCopy*} class holding a map keyed by anchor, so adding or correcting a
 * translation never touches the authoritative wording and a reviewer can read one language end to end. The gate is
 * {@code PrivacyTranslationsTest}: {@code Translated#get} falls back to English <em>silently</em>, so a missing key
 * does not break the page — it quietly serves a German reader an English rights clause, which is the failure nobody
 * notices.
 *
 * <p>Anchors are the ones the page already published and must survive an edit — they are linked and bookmarked.
 */
public record PrivacyClauses(String key, boolean visible, List<Clause> clauses) implements Section {

    /** The stable section key for the privacy body. */
    public static final String KEY = "privacyClauses";

    public PrivacyClauses {
        clauses = clauses == null ? List.of() : List.copyOf(clauses);
    }

    /** The built-in default privacy policy — shown, twelve clauses, in every language the storefront serves. */
    public static PrivacyClauses defaults() {
        return new PrivacyClauses(KEY, true, List.of(

                // The postal address used to be printed here, from {street}/{postalCode}/{city}/{region}. Those are
                // deliberately empty — the real registered address is a private home — so the block rendered as a
                // blank gap. Art. 13(1)(a) wants the controller's identity and contact details, which the name and a
                // working mailbox give; the postal address is a § 5 DDG duty and belongs in the imprint, once.
                clause("who-we-are", "Who we are", """
                        {legalName}, trading as **{tradingName}**, is the data controller for the personal data \
                        described here — meaning we decide why it is used and how. We are a sole trader established \
                        in Germany rather than a company, and our full statutory details, including the postal \
                        address for formal correspondence, are published in the [imprint](/imprint).

                        Privacy enquiries: [{privacyEmail}](mailto:{privacyEmail})

                        Because we are established in Germany, the EU General Data Protection Regulation (GDPR) and \
                        the German Federal Data Protection Act (BDSG) apply to everything described here — wherever \
                        in the world you book from, and wherever you travel to.

                        We are far below the size at which German law requires a designated data protection officer, \
                        so a privacy request goes to the address above and is answered by the owner.

                        This policy covers this website, the booking flow and the support we provide around your \
                        trip. It does not cover third-party sites we link to, which have their own policies."""),

                clause("what-we-collect", "What we collect", """
                        Only what we need to sell you a trip and get you on it. Concretely:

                        - **Your account** — your email address, your first and last name, your phone and WhatsApp \
                        number, your nationality and date of birth, your language and currency, your saved \
                        favourites, the activity levels and any dietary or accessibility notes you choose to store, \
                        and the record of whether you agreed to marketing. Your password is kept as a one-way hash \
                        and is never readable, including by us.
                        - **Your booking** — who is travelling, your hotel or pickup address, your flight number, and \
                        the answers to the questions the experience itself asks. **That last part varies by \
                        experience.** Where a site, a border crossing or an airline requires it, the form may ask for \
                        identity-document details, and those are printed in full on the voucher you download — the \
                        person checking it has to be able to read them.
                        - **Payment** — handled by Stripe. We receive the outcome, the amount, the card brand and the \
                        last four digits. **We never see or store your full card number.**
                        - **Support** — the messages you send us, and any **files or photos** you attach to them.
                        - **Reviews** — what you write and the rating you give. Your name appears only if you asked \
                        for it when you submitted, and then only as a first name and an initial; otherwise the review \
                        is anonymous. We do not publish your country.
                        - **How the site is used** — which experiences were viewed, from what kind of device, in \
                        which language, from which country, and whether the visitor was signed in. **We do not store \
                        your IP address.** It is used in the moment to rate-limit sign-in attempts, and it appears in \
                        our hosting provider's short-lived server logs.""",
                        "Health, dietary and accessibility information", """
                        Anything you tell us about a medical condition, a mobility need or a dietary requirement is \
                        sensitive data and we treat it as such. We use it **only** to make your trip safe and \
                        suitable, and we pass to the supplier running your experience only what they need in order \
                        to do that.

                        A note you save on your profile stays there under your control until you change or clear it. \
                        We do not copy it anywhere else, and it goes when your account goes."""),

                clause("why-we-use-it", "Why we use it, and our legal basis", """
                        - **To deliver your booking** — confirming it, producing your voucher, passing the details to \
                        your guide or driver, and supporting you before and during the trip. Basis: performance of \
                        our contract with you.
                        - **To take payment and prevent fraud.** Basis: contract, and our legitimate interest in \
                        protecting against fraudulent transactions.
                        - **To keep legal, tax and accounting records.** Basis: our legal obligations.
                        - **To see which experiences people look for** — which ones are viewed, from what device and \
                        country. This runs on our own servers, stores nothing on your device, and feeds no profile \
                        about you. Basis: our legitimate interest in knowing what to offer.
                        - **To measure how the site performs, using Google Analytics.** This one does store cookies \
                        on your device, so it runs **only after you agree** — and nothing at all is requested from \
                        Google before you do. Basis: your consent.
                        - **To send marketing**, if you agree to it. Basis: your consent. We record when you gave it \
                        and through which action, and you can withdraw it at any time in your \
                        [profile](/profile). Withdrawing it does not undo anything sent beforehand.
                        - **To act on a health, dietary or accessibility need.** Basis: your explicit consent, given \
                        when you tell us.

                        We do not sell your personal data, and we make no automated decisions about you that produce \
                        legal effects."""),

                clause("sharing", "Who we share it with", """
                        As little as possible, with as few people as possible. This is the whole list.

                        - **The supplier running your experience** — the guide, boat operator or driver receives the \
                        travellers' names, how many of you there are, the pickup details, and any need that matters \
                        for safety. Nothing about your payment, and nothing else.
                        - **Stripe** takes the payment and processes any refund.
                        - **Google Cloud** hosts this site, its database and its stored files, in the `europe-west1` \
                        region in Belgium.
                        - **Google Analytics** receives site-usage data — and only once you have agreed to analytics \
                        cookies.
                        - **Hostinger** delivers our email, so a message we send you passes through their servers.
                        - **Authorities**, where the law requires it, or to establish or defend a legal claim.
                        - **A buyer**, if the business is ever sold or reorganised, with the same protections \
                        carrying over.

                        Everyone on that list handles your data on our instructions under a data processing \
                        agreement — except the authorities, and except the supplier running your trip, who is \
                        responsible in their own right for what they do on the ground."""),

                // The old wording put every supplier transfer on Art. 49(1)(b) GDPR. That derogation is for
                // OCCASIONAL transfers; sending every booking to the same suppliers is systematic, which is exactly
                // what it does not cover. Stating a basis that does not hold is worse than describing the work in
                // progress, so this says what is actually being relied on. The SCC signing is a real to-do.
                clause("transfers", "International transfers", """
                        Your data is held in the European Economic Area: the database, the stored files and the \
                        backups all sit in Google Cloud's `europe-west1` region.

                        Two things leave it.

                        - **What your destination supplier needs.** A trip cannot happen unless the people running it \
                        know who is coming, so the travellers' names, the pickup details and anything relevant to \
                        safety go to the supplier in the destination — today Egypt, for which there is no EU adequacy \
                        decision. We send the minimum the trip requires, for that trip only, and we are putting the \
                        European Commission's Standard Contractual Clauses in place with our suppliers as the \
                        durable basis for these transfers.
                        - **What our processors need.** Google is certified under the EU–US Data Privacy Framework, \
                        so transfers to it rest on the Commission's adequacy decision for the United States. For any \
                        processor not covered by an adequacy decision we use the Standard Contractual Clauses \
                        together with appropriate technical and organisational measures.

                        Countries outside the EEA may not protect data to the standard EU law sets, and in some the \
                        authorities have broader rights of access. You can ask us at any time which safeguards apply \
                        to a particular transfer."""),

                clause("cookies", "Cookies", """
                        We keep cookies to a minimum, and there are only two kinds.

                        - **Essential** — that you are signed in, what is in your cart, the token that stops a form \
                        being submitted from somewhere else, and the language and currency you chose. Without these \
                        there is no booking, so there is no choice for us to offer.
                        - **Analytics** — Google Analytics, so we can see which pages help and which get in the way. \
                        Set **only** if you agree, and never beforehand.

                        **There are no advertising cookies, and we measure no marketing campaigns.** You can change \
                        your answer at any time from the cookie settings link in the footer; withdraw analytics \
                        consent and we tell the tag to stop and delete the cookies it had written.

                        The [cookie policy](/cookies) lists every cookie by name, what it does and how long it \
                        lasts."""),

                clause("retention", "How long we keep it", """
                        - **Booking, payment and invoice records** — for as long as German tax and commercial law \
                        requires, which runs to ten years from the end of the year a record belongs to. We cannot \
                        delete these sooner, even if you ask.
                        - **Your account** — while your account exists. Ask us to close it and we delete or \
                        anonymise everything we are not required to keep.
                        - **Support conversations and their attachments** — after a case closes, so we still have the \
                        context if you come back to us about it.
                        - **Health, dietary and accessibility notes on your profile** — yours to change or clear \
                        whenever you like; they go when your account goes.
                        - **Marketing consent** — the record of the consent and of any withdrawal is kept even after \
                        you withdraw, because proving you were unsubscribed on time needs the date you unsubscribed.
                        - **Site-usage records** — kept to follow trends over time.

                        When a retention period ends we delete the data or irreversibly anonymise it."""),

                clause("your-rights", "Your rights", """
                        You have the right to:

                        - **access** the personal data we hold about you, and receive a copy;
                        - **correct** anything inaccurate or incomplete — much of it you can edit yourself in your \
                        [profile](/profile);
                        - **erase** your data, except where the law requires us to keep it (see how long we keep it, \
                        above);
                        - **restrict** or **object to** how we use it, including anything we do on the basis of a \
                        legitimate interest;
                        - **port** your data to another provider in a machine-readable format;
                        - **withdraw consent** at any time, without affecting anything done before you withdrew it.

                        If you think we have handled your data badly, please tell us first so that we can put it \
                        right. You also have the right to complain to a supervisory authority — either the one where \
                        you live, or the one competent for us: the **Landesbeauftragte für Datenschutz und \
                        Informationsfreiheit Nordrhein-Westfalen (LDI NRW)**.""",
                        "Exercising your rights", """
                        Email [{privacyEmail}](mailto:{privacyEmail}). We answer within **one month** and it costs \
                        you nothing. We may ask you to confirm who you are first, so that nobody else can request \
                        your data."""),

                clause("security", "How we protect it", """
                        Traffic to and from this site is encrypted. Passwords are stored as one-way hashes and are \
                        never readable. Card details never reach our servers — they go from your browser to Stripe. \
                        Administrative access to personal data requires a separate account with its own permissions, \
                        and what that account may see is limited to what the work needs.

                        No system is perfectly secure. If a breach ever puts your rights at risk we will report it \
                        to the supervisory authority within 72 hours and tell you directly without undue delay."""),

                clause("children", "Children", """
                        We sell to adults. Children travel with us often, but their details are always given to us \
                        by the adult making the booking, and we do not knowingly collect data directly from a child. \
                        If you believe a child has given us data, contact us and we will remove it."""),

                clause("changes", "Changes to this policy", """
                        We update this policy when our services or the law change. The date at the top shows the \
                        latest revision, and we will tell you directly if a change materially affects how we use \
                        your data."""),

                clause("contact", "Contact us about privacy", """
                        Email [{privacyEmail}](mailto:{privacyEmail}) for anything on this page, or \
                        [{email}](mailto:{email}) for everything else. Both reach the same place.

                        Our legal name and the postal address for formal correspondence are in the \
                        [imprint](/imprint).

                        You can also use the [contact page](/contact), or read our \
                        [terms & conditions](/terms) and our [cookie policy](/cookies).""")));
    }

    // ── translations ────────────────────────────────────────────────────────────────────────────────
    //
    // One file per language, keyed by anchor, rather than twelve languages interleaved into the twelve clause()
    // calls above — which at this length would be a ~1,900-line record whose English nobody could find. The
    // authoritative English is never touched to add a translation, a reviewer can read one language end to end, and
    // adding a language is a new file plus a line here. Same shape as TermsClauses.
    //
    // German is listed first: German law governs, and it is the home market.

    /**
     * One map per translated language, keyed by {@code <anchor>.heading}, {@code <anchor>.body} or
     * {@code <anchor>.callout.title|body}. A key a language has not translated falls back to English — the page is
     * never broken — but {@code PrivacyTranslationsTest} fails on it, so the fallback is a safety net rather than a
     * shipping state.
     */
    private static final Map<Language, Map<String, String>> TRANSLATIONS = Map.ofEntries(
            Map.entry(Language.GERMAN, PrivacyCopyDe.copy()),
            Map.entry(Language.RUSSIAN, PrivacyCopyRu.copy()),
            Map.entry(Language.ITALIAN, PrivacyCopyIt.copy()),
            Map.entry(Language.DUTCH, PrivacyCopyNl.copy()),
            Map.entry(Language.POLISH, PrivacyCopyPl.copy()),
            Map.entry(Language.UKRAINIAN, PrivacyCopyUk.copy()),
            Map.entry(Language.SPANISH, PrivacyCopyEs.copy()),
            Map.entry(Language.CZECH, PrivacyCopyCs.copy()),
            Map.entry(Language.ROMANIAN, PrivacyCopyRo.copy()),
            Map.entry(Language.HUNGARIAN, PrivacyCopyHu.copy()),
            Map.entry(Language.FRENCH, PrivacyCopyFr.copy()));

    private static Translated<String> copy(String key, String english) {
        Map<Language, String> values = new EnumMap<>(Language.class);
        values.put(Language.ENGLISH, english);
        TRANSLATIONS.forEach((language, translated) -> {
            String text = translated.get(key);
            if (text != null) {
                values.put(language, text);
            }
        });
        return new Translated<>(values);
    }

    private static Clause clause(String anchor, String heading, String body) {
        return new Clause(true, anchor, copy(anchor + ".heading", heading), copy(anchor + ".body", body));
    }

    private static Clause clause(String anchor, String heading, String body, String calloutTitle, String calloutBody) {
        return new Clause(true, anchor, copy(anchor + ".heading", heading), copy(anchor + ".body", body),
                new Clause.Callout(copy(anchor + ".callout.title", calloutTitle),
                        copy(anchor + ".callout.body", calloutBody)));
    }
}
