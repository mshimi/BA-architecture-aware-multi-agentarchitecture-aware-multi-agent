package com.example.demo.content.internal.domain.pages.companypage;

import com.example.demo.content.internal.domain.pages.Image;
import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.content.internal.domain.pages.Translations;
import com.example.demo.shared.domain.i18n.Translated;

/**
 * Who the company is, and its marks — the {@code legalName} used on invoices and legal pages, the {@code tradingName}
 * shown to customers, a one-line {@code tagline}, and the two logo lockups.
 *
 * <p>Two logos because they are not interchangeable: {@code logoHorizontal} is the wide lockup for a header, an email
 * signature or a letterhead, while {@code logoVertical} is the stacked lockup for a square avatar, a social profile
 * or a narrow footer column. Storing both here means a rebrand is one upload each, not a redeploy.
 *
 * <p>{@code legalName} is deliberately <strong>not</strong> translated: it is a registered legal identifier and must
 * appear exactly as filed, in every language. {@code tradingName} is a brand, which is likewise the same everywhere.
 */
public record CompanyIdentity(String key, boolean visible, String legalName, String tradingName,
        Translated<String> tagline, Image logoHorizontal, Image logoVertical) implements Section {

    /** The stable section key for the company identity block. */
    public static final String KEY = "identity";

    /** The built-in default — the details the storefront shipped with, ready for an admin to correct. */
    /**
     * The identity as registered.
     *
     * <p><strong>{@code legalName} is a natural person, not a company.</strong> This shipped as
     * "Not Just Tours GmbH" and the business is an <em>Einzelunternehmen</em>. A {@code Rechtsformzusatz} one does
     * not hold is not a typo: carrying "GmbH" asserts limited liability that does not exist, which is a misleading
     * statement about the trader rather than about the product — and precisely what Abmahnung practice looks for.
     *
     * <p>A sole trader's imprint must name the human being behind it (§ 5 DDG), so {@code legalName} is the
     * founder's registered name and {@code tradingName} stays the brand. Keeping them distinct is what lets the
     * imprint print "Mahmoud Gamal" while the site says "not just tours" everywhere else.
     *
     * <p>Two things follow from the same fact and are handled elsewhere: an Einzelunternehmen has no
     * Handelsregister entry, so {@code CompanyRegistration}'s court and register number do not apply at all (its
     * shipped {@code HRB 00000} is suppressed by the {@code registrationConfirmed} guard), and "Geschäftsführer" is
     * a GmbH office — a sole trader is simply the owner.
     */
    public static CompanyIdentity defaults() {
        return new CompanyIdentity(
                KEY,
                true,
                "Mahmoud Gamal",
                "not just tours",
                Translations.of("Not just tours. Unforgettable experiences.",
                        "Nicht nur Touren. Unvergessliche Erlebnisse.",
                        "Не просто туры. Незабываемые впечатления.",
                        "Non solo tour. Esperienze indimenticabili.",
                        "Niet zomaar tours. Onvergetelijke ervaringen.",
                        "Nie tylko wycieczki. Niezapomniane przeżycia.",
                        "Не просто тури. Незабутні враження.",
                        "No solo tours. Experiencias inolvidables.",
                        "Nejen výlety. Nezapomenutelné zážitky.",
                        "Nu doar tururi. Experiențe de neuitat.",
                        "Nem csak túrák. Felejthetetlen élmények.",
                        "Pas seulement des excursions. Des expériences inoubliables."),
                null, // no horizontal logo until an admin uploads one
                null); // no vertical logo until an admin uploads one
    }
}
