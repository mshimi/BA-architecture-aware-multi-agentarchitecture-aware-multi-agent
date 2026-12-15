package com.example.demo.email.external;

import com.example.demo.content.CompanyQueries;
import com.example.demo.language.Language;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Anti-corruption gateway to the {@code content} module — the brand a mail is dressed in.
 *
 * <p>The wordmark, tagline, logo and support address all live on the company page an admin already maintains,
 * so a rebrand is an edit there rather than a code change here. Read per message rather than cached: it changes
 * about once a year, and the page's own read is a single row.
 */
@Component
public class ContentGateway {

    private final CompanyQueries company;

    ContentGateway(CompanyQueries company) {
        this.company = company;
    }

    /** The brand as it should appear right now, in {@code language} where the copy is translated. */
    public Brand brand(Language language) {
        CompanyQueries.CompanyProfile profile = company.companyProfile();
        Language target = language == null ? Language.ENGLISH : language;
        return new Brand(
                profile.tradingName(),
                profile.legalName(),
                profile.tagline() == null ? "" : profile.tagline().get(target),
                profile.logoMediaId(),
                profile.supportEmail(),
                profile.phone());
    }

    /** What the mail layout needs, in this module's own terms. */
    public record Brand(String tradingName, String legalName, String tagline, Optional<UUID> logoMediaId,
            String supportEmail, String phone) {
    }
}
