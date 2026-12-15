package com.example.demo.content.internal.domain.pages.termspage;

import com.example.demo.content.internal.domain.pages.Clause;
import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.content.internal.domain.pages.Translations;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.language.Language;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * The body of the terms &amp; conditions — the ordered {@link Clause}s a reader navigates by number and links to by
 * anchor. Stable {@link #key()} is {@code "termsClauses"}; each clause hides independently.
 *
 * <p>English is the <strong>authoritative</strong> version, and the clause bodies below are the English ones. Each
 * of the other eleven languages is a {@code TermsCopy*} class holding a map keyed by anchor, so adding or correcting
 * a translation never touches the authoritative wording, and a reviewer can read one language end to end. The
 * "about" clause states the precedence, with the carve-out mandatory consumer law requires: a choice of
 * authoritative language cannot be used to strip a consumer of their home protections.
 *
 * <p>All twelve are now supplied. A translation is <em>faithful</em> or it is not shipped — a reader told less
 * about their own obligations than an English reader has been handed a different contract, and the
 * authoritative-English clause does not cure that. {@code TermsTranslationsTest} is the gate: it fails on a missing
 * key rather than letting it fall back silently, because on this page a silent fallback is a German-speaking
 * consumer reading English liability terms.
 *
 * <p>Anchors are the ones the page already published ({@code #cancellations}, {@code #law}, …) and must survive an
 * edit — they are linked from elsewhere and bookmarked by readers.
 */
public record TermsClauses(String key, boolean visible, List<Clause> clauses) implements Section {

    /** The stable section key for the terms body. */
    public static final String KEY = "termsClauses";

    public TermsClauses {
        clauses = clauses == null ? List.of() : List.copyOf(clauses);
    }

    /** The built-in default terms — shown, sixteen clauses, the copy the storefront shipped with. */
    public static TermsClauses defaults() {
        return new TermsClauses(KEY, true, List.of(
                clause("about", "About these terms", """
                        These terms apply every time you book an excursion, a private tour or an airport or hotel \
                        transfer through {tradingName}. By completing a booking you accept them, so please read them \
                        before you pay.

                        In these terms, **“we”**, **“us”** and **“{tradingName}”** mean the business operating this \
                        site, whose full legal name, address and registration details are set out in the \
                        [imprint](/imprint). **“You”** means the person making the booking, and you confirm you are \
                        authorised to accept these terms on behalf of everyone travelling with you.

                        We sell experiences on the Red Sea in Egypt, and expect to add further destinations over \
                        time. We work with carefully selected local suppliers — guides, boat operators and licensed \
                        drivers — who deliver them on the ground, and we run some experiences ourselves with \
                        certified guides we contract.

                        These terms are published in more than one language. Translations are provided for \
                        convenience; the English version applies, except where mandatory consumer law in your \
                        country of residence provides otherwise."""),

                clause("booking", "Making a booking", """
                        A booking is confirmed only when you receive a confirmation email with a booking reference. \
                        Until then, the availability shown is not reserved for you.

                        - **You need an account to book.** Your bookings, your vouchers and your credit balance all \
                        live in it, and it is how we know that a request to change or cancel a trip really comes \
                        from you.
                        - **Check every detail before you pay** — date, time, pickup address, passenger names and \
                        passenger count. That is the moment they can still be corrected at no cost; afterwards, what \
                        can be changed is limited by the experience's own rules.
                        - Your confirmation repeats all of it. Tell us straight away if anything looks wrong.
                        - Details we cannot verify — an incorrect hotel, an unreachable phone number — are the most \
                        common cause of a missed pickup.""",
                        "Your voucher is your ticket", """
                        Keep the confirmation on your phone. Your guide or driver may ask for the booking reference, \
                        and it is the fastest way for our support team to find you."""),

                clause("prices", "Prices, payment and currency", """
                        Prices are shown per person or per vehicle, as stated on each experience, and include \
                        everything listed under “What's included”. Anything under “Not included” — most often tips, \
                        personal expenses and optional extras bought on the day — is payable locally.

                        - You can browse and pay in your chosen display currency. Your bank may apply its own \
                        conversion rate or a foreign-transaction fee, which is outside our control.
                        - Payments are processed by a PCI-compliant payment provider. We never see or store your full \
                        card number.
                        - Prices can change until a booking is confirmed. Once confirmed, the price on your \
                        confirmation is the price you pay.
                        - Where a deposit option is offered, the balance is due by the deadline shown on your \
                        confirmation. An unpaid balance may result in the booking being released."""),

                clause("withdrawal", "Right of withdrawal", """
                        Most things you buy online in the EU come with a 14-day right of withdrawal. **Travel services \
                        do not.** Under § 312g(2) no. 9 of the German Civil Code (BGB), there is no statutory right of \
                        withdrawal for leisure services supplied on a specific date or within a specific period — \
                        which is exactly what an excursion or a transfer is.

                        Where an experience does carry a statutory right of withdrawal, we tell you so before you pay \
                        and provide the withdrawal instructions and model form with your confirmation.""",
                        "What this means for you", """
                        You cannot cancel simply by invoking the 14-day rule. What you *can* rely on is the \
                        cancellation policy shown on the experience you booked — which is often more generous in \
                        practice than the statutory position would be. Each experience states its own; read it before \
                        you pay."""),

                clause("changes-by-you", "Changing your booking", """
                        Plans move, and we would rather move with you than have you cancel. Contact us as early as you \
                        can and we will do our best to accommodate a change.

                        - **Date or time changes** depend on availability. If the new date carries a different price, \
                        the difference is payable (or refundable).
                        - **Pickup address changes** are usually straightforward up to 24 hours before your \
                        experience. A pickup outside the original area may change the price.
                        - **Passenger numbers** can normally be reduced up to the free-cancellation deadline; after \
                        that, the places are already reserved and are charged.
                        - **Names** can be corrected free of charge at any time. Please make sure they match the \
                        passport or ID your group will travel with."""),

                clause("cancellations", "Cancellations and refunds", """
                        **Every experience sets its own cancellation policy — there is no house default.** The policy \
                        that governs your booking is the one shown on the experience before you pay; it is repeated \
                        on your confirmation and on your voucher.

                        - **Read it before you buy.** The policy is part of what you are choosing, alongside the \
                        price and the time.
                        - **Some experiences cannot be cancelled at all.** Where we commit to a flight seat or a \
                        timed ticket on your behalf, that commitment cannot be undone — those experiences are marked \
                        non-refundable before you pay.
                        - **What comes back is credit.** Cancelling within the policy returns the refundable \
                        amount — after any cancellation fee the policy sets — to your balance as credit.
                        - **Credit from a cancellation never expires**, and it can be spent on anything we sell.
                        - **You can ask for the money instead, at any time.** Request a payout on your \
                        [credit page](/profile/credits); it takes around five working days to reach you.
                        - **Timings run from the experience's local start time in the destination**, not from your \
                        home time zone — worth checking when the two are hours apart.
                        - **Not showing up, or arriving too late to join, counts as a late cancellation** and is not \
                        refundable.
                        - **If a supplier cannot deliver for a reason within their control, you get the full amount \
                        back** regardless of the policy above.""",
                        "How to read a cancellation policy", """
                        Most policies are graduated rather than all-or-nothing: a period in which you get everything \
                        back, then one in which you get part of it, then none. The experience shows every step and \
                        the exact moment each one ends. A policy with no steps at all means the booking is \
                        non-refundable from the moment you pay."""),

                clause("changes-by-us", "If we have to change or cancel", """
                        Occasionally we have to change an experience. Where the change is minor — a slightly different \
                        itinerary order, a comparable vehicle, a different guide — we will let you know but the \
                        booking stands.

                        If we make a **significant** change (a materially different itinerary, a different date, or a \
                        price increase) or cancel entirely, you may choose one of the following:

                        - accept the change,
                        - move to a comparable alternative, paying or receiving the difference in price, or
                        - cancel and receive a full refund.

                        Safety comes first. Weather, sea conditions, and decisions by port or aviation authorities can \
                        force a cancellation at short notice. In those cases we will offer an alternative date or a \
                        full refund, but we are not able to cover onward costs such as flights or hotel nights — which \
                        is why we recommend travel insurance."""),

                clause("excursions", "On the day: excursions", """
                        - **Be ready early.** Please be at the pickup point 10 minutes before the stated time. Drivers \
                        run to a schedule with other guests aboard and cannot wait indefinitely.
                        - **Bring photo ID.** Many sites, checkpoints and border crossings require it, and some \
                        destinations ask for a passport rather than a national ID card.
                        - **Fitness and health.** Each experience lists its physical demands and any restrictions — \
                        for example on pregnancy, back or heart conditions, or diving. Please take these seriously and \
                        tell us about any condition, mobility need, allergy or dietary requirement when you book so we \
                        can plan for it.
                        - **Children** must be accompanied by an adult. Minimum ages and child pricing are shown on \
                        each experience.
                        - **Your guide's instructions** exist for your safety. We may end an experience without a \
                        refund if a guest behaves unsafely, is under the influence, or puts others at risk."""),

                clause("transfers", "On the day: airport and hotel transfers", """
                        Give us your flight number when you book. We track the flight you booked and move your pickup \
                        with it automatically, so an early or delayed arrival does not leave you stranded.

                        - **Airport pickups** include 60 minutes of free waiting time from the actual landing time — \
                        enough for immigration and baggage in normal conditions.
                        - **Hotel and address pickups** include 15 minutes of free waiting time from the agreed time.
                        - **If you cannot find your driver**, call us before leaving the terminal or the meeting \
                        point. Leaving without contacting us counts as a no-show and is not refundable.
                        - **Luggage.** The vehicle class you book has a stated capacity. Oversized items — golf clubs, \
                        diving gear, surfboards, wheelchairs — must be declared in advance so we can send a suitable \
                        vehicle.
                        - **Child seats** are available on request and should be added at booking; local law on child \
                        restraints applies."""),

                clause("your-responsibilities", "Your responsibilities", """
                        - **Travel documents.** Valid passports, visas and any entry permits are your responsibility. \
                        We cannot refund a booking missed because of a document problem.
                        - **Insurance.** We strongly recommend comprehensive travel insurance covering medical costs, \
                        cancellation and your planned activities — several water sports need specific cover.
                        - **Accurate information.** Contact details that reach you while you are travelling, and an \
                        accurate pickup address, are what make a smooth pickup possible.
                        - **Respect.** Please treat guides, drivers, other guests, wildlife and heritage sites with \
                        care, and follow local law and custom.
                        - **Damage.** You are responsible for any damage you or your party cause to a vehicle, vessel \
                        or equipment."""),

                clause("liability", "Our liability", """
                        We take reasonable care in selecting and monitoring our suppliers, and we are responsible for \
                        delivering the experience you booked as described.

                        We are **not** liable for loss or damage caused by events outside our reasonable control, \
                        including extreme weather, sea conditions, strikes, civil unrest, epidemics, or decisions by \
                        port, police or aviation authorities. Nor are we liable for indirect losses such as missed \
                        flights, missed connections or lost earnings.

                        Nothing in these terms limits our liability for death or personal injury caused by our \
                        negligence, for fraud, or for anything else that cannot lawfully be excluded. Where our \
                        liability is limited, it is limited to the total amount you paid for the affected booking."""),

                clause("complaints", "Complaints", """
                        If something is wrong, tell your guide or driver at the time — most problems can be fixed on \
                        the spot, and almost none can be fixed after you get home.

                        If it cannot be resolved there, contact us within **30 days** of your experience at \
                        [{email}](mailto:{email}) with your booking reference and any photos. We aim to acknowledge \
                        every complaint within 48 hours and to resolve it within 14 days."""),

                clause("content", "Our content", """
                        The text, photography, itineraries, branding and software on this site belong to us or our \
                        partners. You are welcome to use the site to plan and book your trip; you may not copy, scrape \
                        or republish our content commercially without written permission.

                        Reviews and photos you submit remain yours, but you give us permission to display them on our \
                        site and marketing channels alongside your first name and country."""),

                clause("changes-to-terms", "Changes to these terms", """
                        We may update these terms as our services change or the law requires. The version that applies \
                        to your booking is the one published when you booked, so a later change never alters a booking \
                        you have already made.

                        The date at the top of this page tells you when it was last revised."""),

                clause("law", "Governing law", """
                        These terms are governed by **German law**. If you are a consumer resident in another country, \
                        this choice does not deprive you of the protection of the mandatory consumer law of your \
                        country of residence.

                        For consumers, the courts of your place of residence are available to you. Where you are a \
                        business, or where you have no general place of jurisdiction in Germany, the courts of our \
                        registered seat in {postalCode} {city} have jurisdiction.""",
                        "Consumer arbitration", """
                        We are neither obliged nor willing to take part in dispute resolution proceedings before a \
                        consumer arbitration board (Verbraucherschlichtungsstelle) under the German VSBG. That does \
                        not affect your right to go to court, or to contact us directly — which is almost always \
                        faster."""),

                // This used to repeat the whole imprint — legal name, street address, register court, register
                // number, "represented by" and VAT id. Three reasons it does not any more: a second copy of the
                // statutory identity can drift from the first, several of those fields do not exist for a sole
                // trader (there is no Handelsregister entry and no Geschäftsführer), and it published a street
                // address that is a private home. The imprint remains the one canonical place for all of it.
                clause("contact", "How to reach us", """
                        Email [{email}](mailto:{email})
                        Phone [{phone}](tel:{phoneHref})
                        {openingHours}

                        For guests already travelling, that number answers around the clock.

                        Our full legal name, address and registration details are in the [imprint](/imprint). You can \
                        also use the [contact page](/contact), or read our [privacy policy](/privacy) to see how we \
                        handle your data.""")));
    }

    // ── translations ────────────────────────────────────────────────────────────────────────────────
    //
    // Held apart from the English clauses above, keyed by anchor, rather than interleaved with them. Three reasons:
    // the English wording — the authoritative version — is never touched when a translation is added or corrected;
    // a reviewer can read one language end to end; and adding a language is a new file, not an edit to sixteen
    // call sites. Twelve languages interleaved inline would be a 5,000-line record whose English clauses nobody
    // could find.
    //
    // German is listed first because German law governs these terms and it is the home market.

    /**
     * One map per translated language, keyed by {@code <anchor>.heading}, {@code <anchor>.body} or
     * {@code <anchor>.callout.title|body}. A language is added by writing a {@code TermsCopy*} class and
     * registering it here; nothing else changes. A key a language has not translated falls back to English — the
     * page is never broken — but {@code TermsTranslationsTest} fails on it, so the fallback is a safety net rather
     * than a shipping state.
     */
    private static final Map<Language, Map<String, String>> TRANSLATIONS = Map.ofEntries(
            Map.entry(Language.GERMAN, TermsCopyDe.copy()),
            Map.entry(Language.RUSSIAN, TermsCopyRu.copy()),
            Map.entry(Language.ITALIAN, TermsCopyIt.copy()),
            Map.entry(Language.DUTCH, TermsCopyNl.copy()),
            Map.entry(Language.POLISH, TermsCopyPl.copy()),
            Map.entry(Language.UKRAINIAN, TermsCopyUk.copy()),
            Map.entry(Language.SPANISH, TermsCopyEs.copy()),
            Map.entry(Language.CZECH, TermsCopyCs.copy()),
            Map.entry(Language.ROMANIAN, TermsCopyRo.copy()),
            Map.entry(Language.HUNGARIAN, TermsCopyHu.copy()),
            Map.entry(Language.FRENCH, TermsCopyFr.copy()));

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
