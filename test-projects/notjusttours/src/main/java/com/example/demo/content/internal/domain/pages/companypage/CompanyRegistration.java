package com.example.demo.content.internal.domain.pages.companypage;

import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.content.internal.domain.pages.Translations;
import com.example.demo.shared.domain.i18n.Translated;

/**
 * The statutory registration details a German company must publish — the commercial-register court and number, who
 * represents the company, and the VAT identification number. Together with {@link CompanyIdentity} and
 * {@link CompanyAddress} this is everything an imprint (§ 5 DDG) needs.
 *
 * <p>{@code court} is {@link Translated} because a court's name is rendered differently across the storefront's
 * languages (and transliterated for the Cyrillic ones); its default is the same value everywhere until an admin
 * localises it. The rest are identifiers — a register number, a person's name, a VAT ID — which must appear exactly
 * as registered in every language, so they stay plain {@link String}s.
 */
public record CompanyRegistration(String key, boolean visible, Translated<String> court, String registrationNumber,
        String managingDirector, String vatId) implements Section {

    /** The stable section key for the registration block. */
    public static final String KEY = "registration";

    /**
     * The built-in default — <strong>placeholders</strong>. These are legally required to be correct before the site
     * goes live, so they ship obviously fake (a zeroed register number and VAT ID) rather than plausibly wrong.
     */
    public static CompanyRegistration defaults() {
        return new CompanyRegistration(
                KEY,
                true,
                Translations.same("Amtsgericht Bochum"),
                "HRB 00000",
                "—",
                "DE000000000");
    }
}
