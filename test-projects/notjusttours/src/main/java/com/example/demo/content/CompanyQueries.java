package com.example.demo.content;

import com.example.demo.shared.domain.i18n.Translated;
import java.util.Optional;
import java.util.UUID;

/**
 * Read API for the company's own details — the marks and contact points an admin maintains on the company page
 * ({@code /admin/content}), for the parts of the platform that are not the storefront and cannot read page
 * sections.
 *
 * <p>Added for {@code email}, which needs a wordmark, a logo and a support address in every message it sends.
 * The alternative was hard-coding the brand into the mail layout, which would make a rebrand a code change in
 * two places — exactly what the company page exists to prevent.
 *
 * <p>Returns the <strong>effective</strong> details: the admin's saved values where the company page has been
 * edited, the shipped defaults otherwise. Never empty, so a caller never has to carry its own fallback brand.
 */
public interface CompanyQueries {

    /** The company as it should be presented right now. */
    CompanyProfile companyProfile();

    /**
     * The statutory imprint — everything § 5 DDG requires, in one value, for the surfaces that must print it and
     * cannot read page sections. Added for the PDF travel voucher, which a customer may hand to a supplier abroad
     * and which therefore has to identify the company properly.
     *
     * <p>Kept separate from {@link #companyProfile()} rather than widening it: the two answer different questions
     * and change on different occasions — the profile when the brand changes, the imprint when the registration
     * does — and {@code email} would otherwise carry six fields it will never print.
     */
    CompanyImprint companyImprint();

    /**
     * @param legalName     the registered name, for a footer's legal line — never translated
     * @param tradingName   the brand customers know
     * @param tagline       the one-liner under the wordmark
     * @param logoMediaId   the horizontal lockup's media id, or empty when none is set
     * @param supportEmail  the address a recipient should reply to for help
     * @param phone         display-formatted, as it should be printed
     * @param whatsappNumber digits only, for a {@code wa.me} link
     */
    record CompanyProfile(String legalName, String tradingName, Translated<String> tagline,
            Optional<UUID> logoMediaId, String supportEmail, String phone, String whatsappNumber) {
    }

    /**
     * Everything a legal footer needs. The address lines are {@link Translated} because an address is routinely
     * transliterated for the Cyrillic languages and region/country names differ outright; the identifiers — register
     * number, VAT id, the director's name — are plain strings, because they must read exactly as registered in every
     * language.
     *
     * @param registrationConfirmed whether {@code court}, {@code registrationNumber}, {@code managingDirector} and
     *                              {@code vatId} are real. <strong>False means they are still the shipped
     *                              placeholders</strong> ({@code HRB 00000}, {@code DE000000000}, a dash for the
     *                              director) because nobody has filled the company page yet. A caller printing a
     *                              legal document MUST check this and omit the registration block rather than print
     *                              a fake German register number on something a customer hands to a supplier. The
     *                              flag is computed here because {@code content} is the only module that knows what
     *                              its own defaults are.
     */
    record CompanyImprint(String legalName,
            Translated<String> street, String postalCode, Translated<String> city,
            Translated<String> region, Translated<String> country,
            Translated<String> court, String registrationNumber, String managingDirector, String vatId,
            boolean registrationConfirmed) {
    }
}
