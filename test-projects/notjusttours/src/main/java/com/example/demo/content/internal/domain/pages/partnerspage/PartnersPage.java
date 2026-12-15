package com.example.demo.content.internal.domain.pages.partnerspage;

import com.example.demo.content.internal.domain.pages.Page;
import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.content.internal.domain.pages.seo.SeoMeta;
import java.util.List;

/**
 * The storefront <strong>become a partner</strong> page — its {@link #key() key} ({@code "partners"}) and default,
 * ordered {@link Section}s (hero → reach figures → who we work with → benefits → how it works → requirements →
 * closing card). Served by {@code GET /api/frontend/pages/partners} until an admin saves an override.
 *
 * <p>A conversion page rather than a document, and one whose claims are commercial commitments — no listing fee, a
 * payout cycle, a 24-hour cancellation policy. Those move with the business, so the page had to stop moving with
 * the release cycle.
 */
public final class PartnersPage extends Page {

    public static final String KEY = "partners";

    @Override
    public String key() {
        return KEY;
    }

    @Override
    public List<Section> sections() {
        return List.of(PartnersHero.defaults(), PartnersReach.defaults(), PartnersAudiences.defaults(),
                PartnersBenefits.defaults(), PartnersSteps.defaults(), PartnersRequirements.defaults(),
                PartnersCta.defaults(),
                SeoMeta.of("Become a partner",
                        "Fill your boats, buses and tours with travellers who book ahead. No listing fee, paid on schedule."));
    }
}
