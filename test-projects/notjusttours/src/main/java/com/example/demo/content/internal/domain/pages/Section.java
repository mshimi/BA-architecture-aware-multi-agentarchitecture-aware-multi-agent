package com.example.demo.content.internal.domain.pages;

import com.example.demo.content.internal.domain.pages.aboutpage.AboutCta;
import com.example.demo.content.internal.domain.pages.aboutpage.AboutHero;
import com.example.demo.content.internal.domain.pages.aboutpage.AboutJourney;
import com.example.demo.content.internal.domain.pages.aboutpage.AboutMission;
import com.example.demo.content.internal.domain.pages.aboutpage.AboutStats;
import com.example.demo.content.internal.domain.pages.aboutpage.AboutTeam;
import com.example.demo.content.internal.domain.pages.aboutpage.AboutValues;
import com.example.demo.content.internal.domain.pages.auth.AuthAside;
import com.example.demo.content.internal.domain.pages.companypage.CompanyAddress;
import com.example.demo.content.internal.domain.pages.companypage.CompanyContact;
import com.example.demo.content.internal.domain.pages.companypage.CompanyIdentity;
import com.example.demo.content.internal.domain.pages.companypage.CompanyRegistration;
import com.example.demo.content.internal.domain.pages.careerspage.CareersCta;
import com.example.demo.content.internal.domain.pages.careerspage.CareersHero;
import com.example.demo.content.internal.domain.pages.careerspage.CareersHiring;
import com.example.demo.content.internal.domain.pages.careerspage.CareersPerks;
import com.example.demo.content.internal.domain.pages.careerspage.CareersRoles;
import com.example.demo.content.internal.domain.pages.careerspage.CareersValues;
import com.example.demo.content.internal.domain.pages.companypage.CompanySocials;
import com.example.demo.content.internal.domain.pages.companypage.CompanyStats;
import com.example.demo.content.internal.domain.pages.partnerspage.PartnersAudiences;
import com.example.demo.content.internal.domain.pages.partnerspage.PartnersBenefits;
import com.example.demo.content.internal.domain.pages.partnerspage.PartnersCta;
import com.example.demo.content.internal.domain.pages.partnerspage.PartnersHero;
import com.example.demo.content.internal.domain.pages.partnerspage.PartnersReach;
import com.example.demo.content.internal.domain.pages.partnerspage.PartnersRequirements;
import com.example.demo.content.internal.domain.pages.partnerspage.PartnersSteps;
import com.example.demo.content.internal.domain.pages.seo.SeoMeta;
import com.example.demo.content.internal.domain.pages.companypage.CompanyTrust;
import com.example.demo.content.internal.domain.pages.contactpage.ContactChannels;
import com.example.demo.content.internal.domain.pages.contactpage.ContactForm;
import com.example.demo.content.internal.domain.pages.contactpage.ContactHelp;
import com.example.demo.content.internal.domain.pages.contactpage.ContactHero;
import com.example.demo.content.internal.domain.pages.contactpage.ContactHours;
import com.example.demo.content.internal.domain.pages.contactpage.ContactUrgent;
import com.example.demo.content.internal.domain.pages.cookiespage.CookieTable;
import com.example.demo.content.internal.domain.pages.cookiespage.CookiesClauses;
import com.example.demo.content.internal.domain.pages.cookiespage.CookiesIntro;
import com.example.demo.content.internal.domain.pages.excursionspage.ExcursionsHero;
import com.example.demo.content.internal.domain.pages.faqpage.FaqHero;
import com.example.demo.content.internal.domain.pages.imprintpage.ImprintCards;
import com.example.demo.content.internal.domain.pages.imprintpage.ImprintDisclosures;
import com.example.demo.content.internal.domain.pages.imprintpage.ImprintIntro;
import com.example.demo.content.internal.domain.pages.layoutpage.CookieBanner;
import com.example.demo.content.internal.domain.pages.layoutpage.NotFoundContent;
import com.example.demo.content.internal.domain.pages.layoutpage.SiteFooter;
import com.example.demo.content.internal.domain.pages.legal.LegalCta;
import com.example.demo.content.internal.domain.pages.privacypage.PrivacyClauses;
import com.example.demo.content.internal.domain.pages.privacypage.PrivacyIntro;
import com.example.demo.content.internal.domain.pages.termspage.TermsClauses;
import com.example.demo.content.internal.domain.pages.termspage.TermsIntro;
import com.example.demo.content.internal.domain.pages.transferspage.SelectedTripCategories;
import com.example.demo.content.internal.domain.pages.transferspage.SelectedTripExcursions;
import com.example.demo.content.internal.domain.pages.transferspage.TransfersHero;
import com.example.demo.content.internal.domain.pages.transferspage.TransfersWhy;
import com.example.demo.content.internal.domain.pages.homepage.Destinations;
import com.example.demo.content.internal.domain.pages.homepage.FaqSection;
import com.example.demo.content.internal.domain.pages.homepage.Hero;
import com.example.demo.content.internal.domain.pages.homepage.TopSellers;
import com.example.demo.content.internal.domain.pages.homepage.HowItWorks;
import com.example.demo.content.internal.domain.pages.homepage.SeoText;
import com.example.demo.content.internal.domain.pages.homepage.Services;
import com.example.demo.content.internal.domain.pages.homepage.Testimonials;
import com.example.demo.content.internal.domain.pages.homepage.WhyChooseUs;
import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;

/**
 * A typed page section — the reusable building block a page is composed of, stored polymorphically inside the page's
 * JSON document. Concrete sections (e.g. {@link Hero}) are records carrying their own typed, translatable content;
 * Jackson tags each with a {@code type} discriminator so the right section is restored on read. Every section carries a
 * stable {@link #key()} (its handle within the page) and can be hidden without deleting it via {@link #visible()} (the
 * admin hide / show toggle).
 *
 * <p>Deliberately <strong>not sealed</strong>: each page's sections live in that page's own package (e.g.
 * {@code …pages.homepage}), which the unnamed-module rule for sealed types would forbid. New section types are added by
 * writing a record in the relevant page package and registering it here in {@link JsonSubTypes}.
 */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "type")
@JsonSubTypes({
    @JsonSubTypes.Type(value = Hero.class, name = "hero"),
    @JsonSubTypes.Type(value = Services.class, name = "services"),
    @JsonSubTypes.Type(value = HowItWorks.class, name = "howItWorks"),
    @JsonSubTypes.Type(value = WhyChooseUs.class, name = "whyChooseUs"),
    @JsonSubTypes.Type(value = Testimonials.class, name = "testimonials"),
    @JsonSubTypes.Type(value = FaqSection.class, name = "faq"),
    @JsonSubTypes.Type(value = AuthAside.class, name = "authAside"),
    @JsonSubTypes.Type(value = AboutHero.class, name = "aboutHero"),
    @JsonSubTypes.Type(value = AboutMission.class, name = "aboutMission"),
    @JsonSubTypes.Type(value = AboutStats.class, name = "aboutStats"),
    @JsonSubTypes.Type(value = AboutValues.class, name = "aboutValues"),
    @JsonSubTypes.Type(value = AboutJourney.class, name = "aboutJourney"),
    @JsonSubTypes.Type(value = AboutTeam.class, name = "aboutTeam"),
    @JsonSubTypes.Type(value = AboutCta.class, name = "aboutCta"),
    @JsonSubTypes.Type(value = ExcursionsHero.class, name = "excursionsHero"),
    @JsonSubTypes.Type(value = FaqHero.class, name = "faqHero"),
    @JsonSubTypes.Type(value = TransfersHero.class, name = "transfersHero"),
    @JsonSubTypes.Type(value = TransfersWhy.class, name = "transfersWhy"),
    @JsonSubTypes.Type(value = SelectedTripCategories.class, name = "selectedTripCategories"),
    @JsonSubTypes.Type(value = SelectedTripExcursions.class, name = "selectedTripExcursions"),
    @JsonSubTypes.Type(value = CompanyIdentity.class, name = "companyIdentity"),
    @JsonSubTypes.Type(value = CompanyContact.class, name = "companyContact"),
    @JsonSubTypes.Type(value = CompanyAddress.class, name = "companyAddress"),
    @JsonSubTypes.Type(value = CompanyRegistration.class, name = "companyRegistration"),
    @JsonSubTypes.Type(value = CompanyStats.class, name = "companyStats"),
    @JsonSubTypes.Type(value = CompanyTrust.class, name = "companyTrust"),
    @JsonSubTypes.Type(value = CompanySocials.class, name = "companySocials"),
    @JsonSubTypes.Type(value = LegalCta.class, name = "legalCta"),
    @JsonSubTypes.Type(value = TermsIntro.class, name = "termsIntro"),
    @JsonSubTypes.Type(value = TermsClauses.class, name = "termsClauses"),
    @JsonSubTypes.Type(value = PrivacyIntro.class, name = "privacyIntro"),
    @JsonSubTypes.Type(value = PrivacyClauses.class, name = "privacyClauses"),
    @JsonSubTypes.Type(value = CookiesIntro.class, name = "cookiesIntro"),
    @JsonSubTypes.Type(value = CookiesClauses.class, name = "cookiesClauses"),
    @JsonSubTypes.Type(value = CookieTable.class, name = "cookieTable"),
    @JsonSubTypes.Type(value = ImprintIntro.class, name = "imprintIntro"),
    @JsonSubTypes.Type(value = ImprintCards.class, name = "imprintCards"),
    @JsonSubTypes.Type(value = ImprintDisclosures.class, name = "imprintDisclosures"),
    @JsonSubTypes.Type(value = ContactHero.class, name = "contactHero"),
    @JsonSubTypes.Type(value = ContactChannels.class, name = "contactChannels"),
    @JsonSubTypes.Type(value = ContactForm.class, name = "contactForm"),
    @JsonSubTypes.Type(value = ContactHelp.class, name = "contactHelp"),
    @JsonSubTypes.Type(value = ContactHours.class, name = "contactHours"),
    @JsonSubTypes.Type(value = ContactUrgent.class, name = "contactUrgent"),
    @JsonSubTypes.Type(value = SiteFooter.class, name = "siteFooter"),
    @JsonSubTypes.Type(value = CookieBanner.class, name = "cookieBanner"),
    @JsonSubTypes.Type(value = NotFoundContent.class, name = "notFound"),
    @JsonSubTypes.Type(value = Destinations.class, name = "destinations"),
    @JsonSubTypes.Type(value = TopSellers.class, name = "topSellers"),
    @JsonSubTypes.Type(value = CareersHero.class, name = "careersHero"),
    @JsonSubTypes.Type(value = CareersValues.class, name = "careersValues"),
    @JsonSubTypes.Type(value = CareersPerks.class, name = "careersPerks"),
    @JsonSubTypes.Type(value = CareersRoles.class, name = "careersRoles"),
    @JsonSubTypes.Type(value = CareersHiring.class, name = "careersHiring"),
    @JsonSubTypes.Type(value = CareersCta.class, name = "careersCta"),
    @JsonSubTypes.Type(value = PartnersHero.class, name = "partnersHero"),
    @JsonSubTypes.Type(value = PartnersReach.class, name = "partnersReach"),
    @JsonSubTypes.Type(value = PartnersAudiences.class, name = "partnersAudiences"),
    @JsonSubTypes.Type(value = PartnersBenefits.class, name = "partnersBenefits"),
    @JsonSubTypes.Type(value = PartnersSteps.class, name = "partnersSteps"),
    @JsonSubTypes.Type(value = PartnersRequirements.class, name = "partnersRequirements"),
    @JsonSubTypes.Type(value = PartnersCta.class, name = "partnersCta"),
    @JsonSubTypes.Type(value = SeoMeta.class, name = "seo"),
    @JsonSubTypes.Type(value = SeoText.class, name = "seoText")
})
public interface Section {

    /**
     * A stable per-instance handle for this section within its page, unique among the page's sections. Lets an admin
     * edit or reorder one section — and lets a page carry two sections of the same {@code type} — without depending on
     * list position. Distinct from the {@code type} discriminator (the section's kind): a page with two hero-type
     * banners might key them {@code "hero"} and {@code "hero-secondary"}.
     */
    String key();

    /** Whether the section is shown; {@code false} hides it without removing it. */
    boolean visible();

    /**
     * The {@code type} discriminator Jackson tags {@code section} with — read straight off the {@link JsonSubTypes}
     * registry above, so it cannot drift from what the wire actually carries. Used to name a section in an error
     * message in the admin's own vocabulary; falls back to the simple class name for an unregistered type.
     */
    static String typeName(Section section) {
        for (JsonSubTypes.Type type : Section.class.getAnnotation(JsonSubTypes.class).value()) {
            if (type.value().equals(section.getClass())) {
                return type.name();
            }
        }
        return section.getClass().getSimpleName();
    }
}
