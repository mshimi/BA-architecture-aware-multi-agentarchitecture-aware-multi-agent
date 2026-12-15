package com.example.demo.content.internal.queries;

import com.example.demo.content.CompanyQueries;
import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.content.internal.domain.pages.companypage.CompanyAddress;
import com.example.demo.content.internal.domain.pages.companypage.CompanyContact;
import com.example.demo.content.internal.domain.pages.companypage.CompanyIdentity;
import com.example.demo.content.internal.domain.pages.companypage.CompanyPage;
import com.example.demo.content.internal.domain.pages.companypage.CompanyRegistration;
import com.example.demo.shared.annotations.Queries;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.annotation.Transactional;

/**
 * Serves {@link CompanyQueries} from the company page's own sections.
 *
 * <p>Reads through {@link PageContentQueries#sections}, so it inherits the same "saved override, else built-in
 * defaults" rule the storefront gets — which is what lets the port promise a profile that is never empty.
 *
 * <p>One deliberate difference from the storefront read: a section an admin has HIDDEN still answers here.
 * Hiding the contact block means "do not print this on the company page", not "the company has no support
 * address" — and a mail with no reply-to address would be a worse outcome than showing one the page omits.
 */
@Queries
class CompanyQueriesHandler implements CompanyQueries {

    private static final Logger log = LoggerFactory.getLogger(CompanyQueriesHandler.class);

    private final PageContentQueries pages;

    CompanyQueriesHandler(PageContentQueries pages) {
        this.pages = pages;
    }

    @Override
    @Transactional(readOnly = true)
    public CompanyProfile companyProfile() {
        // The visible-only read is the storefront's; fall back to the shipped section when a block is hidden.
        List<Section> sections = pages.sections(CompanyPage.KEY).orElseGet(List::of);
        CompanyIdentity identity = section(sections, CompanyIdentity.class).orElseGet(CompanyIdentity::defaults);
        CompanyContact contact = section(sections, CompanyContact.class).orElseGet(CompanyContact::defaults);

        return new CompanyProfile(
                identity.legalName(),
                identity.tradingName(),
                identity.tagline(),
                Optional.ofNullable(identity.logoHorizontal()).map(image -> image.id()),
                contact.supportEmail(),
                contact.phone(),
                contact.whatsappNumber());
    }

    @Override
    @Transactional(readOnly = true)
    public CompanyImprint companyImprint() {
        List<Section> sections = pages.sections(CompanyPage.KEY).orElseGet(List::of);
        CompanyIdentity identity = section(sections, CompanyIdentity.class).orElseGet(CompanyIdentity::defaults);
        CompanyAddress address = section(sections, CompanyAddress.class).orElseGet(CompanyAddress::defaults);
        CompanyRegistration registration =
                section(sections, CompanyRegistration.class).orElseGet(CompanyRegistration::defaults);

        boolean confirmed = isRegistrationConfirmed(registration);
        if (!confirmed) {
            // Loud, because the consequence is a fake register number printed on a document a customer hands to a
            // supplier. One line per read is acceptable: this stops the day somebody fills the company page.
            log.warn("Company registration is still the shipped placeholder ({} / {}) — legal documents will omit "
                    + "the registration block until the company page is completed",
                    registration.registrationNumber(), registration.vatId());
        }

        return new CompanyImprint(
                identity.legalName(),
                address.street(), address.postalCode(), address.city(), address.region(), address.country(),
                registration.court(), registration.registrationNumber(), registration.managingDirector(),
                registration.vatId(),
                confirmed);
    }

    /**
     * Whether the registration block holds real values rather than the placeholders {@link CompanyRegistration}
     * ships. Compared against {@code defaults()} rather than against hard-coded literals, so the check cannot drift
     * away from the values it is meant to catch — change a default and this still recognises it.
     */
    private static boolean isRegistrationConfirmed(CompanyRegistration registration) {
        CompanyRegistration placeholder = CompanyRegistration.defaults();
        return !placeholder.registrationNumber().equals(registration.registrationNumber())
                && !placeholder.vatId().equals(registration.vatId())
                && !placeholder.managingDirector().equals(registration.managingDirector());
    }

    private static <T extends Section> Optional<T> section(List<Section> sections, Class<T> type) {
        return sections.stream().filter(type::isInstance).map(type::cast).findFirst();
    }
}
