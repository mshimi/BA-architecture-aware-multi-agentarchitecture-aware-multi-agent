package com.example.demo.fulfilment.internal.external;

import com.example.demo.content.CompanyQueries;
import com.example.demo.shared.domain.i18n.Translated;
import org.springframework.stereotype.Component;

/**
 * Anti-corruption gateway over the {@code content} module — the single place fulfilment reads the company's own
 * details, to print them on a travel voucher. Wraps {@link CompanyQueries} and folds its two records into one
 * fulfilment-owned {@link CompanyDetails}, so no content type leaks past this gateway.
 *
 * <p>Both reads happen together because a voucher needs both halves at once: the brand for its letterhead and the
 * statutory imprint for its footer.
 *
 * <p>The bean name is prefixed because {@code email} has a class of the same simple name; without it the two
 * would collide on the default bean name at startup.
 */
@Component("fulfilmentContentGateway")
public class ContentGateway {

    private final CompanyQueries company;

    public ContentGateway(CompanyQueries company) {
        this.company = company;
    }

    /** The company as a voucher should present it. Never empty — the port falls back to shipped defaults. */
    public CompanyDetails companyDetails() {
        CompanyQueries.CompanyProfile profile = company.companyProfile();
        CompanyQueries.CompanyImprint imprint = company.companyImprint();

        return new CompanyDetails(
                profile.tradingName(),
                imprint.legalName(),
                profile.supportEmail(),
                profile.phone(),
                profile.whatsappNumber(),
                imprint.street(),
                imprint.postalCode(),
                imprint.city(),
                imprint.region(),
                imprint.country(),
                imprint.court(),
                imprint.registrationNumber(),
                imprint.managingDirector(),
                imprint.vatId(),
                imprint.registrationConfirmed());
    }

    /**
     * Everything a voucher prints about the company issuing it.
     *
     * @param registrationConfirmed whether the register number, VAT id and director are real rather than the
     *                              placeholders {@code content} ships. <strong>When false the registration block
     *                              must be omitted</strong>: printing {@code HRB 00000} on a document a customer
     *                              hands to a supplier is worse than printing nothing.
     */
    public record CompanyDetails(
            String tradingName,
            String legalName,
            String supportEmail,
            String phone,
            String whatsappNumber,
            Translated<String> street,
            String postalCode,
            Translated<String> city,
            Translated<String> region,
            Translated<String> country,
            Translated<String> court,
            String registrationNumber,
            String managingDirector,
            String vatId,
            boolean registrationConfirmed) {
    }
}
