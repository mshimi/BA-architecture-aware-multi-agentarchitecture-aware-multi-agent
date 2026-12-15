package com.example.demo.content.internal.domain.pages.aboutpage;

import com.example.demo.content.internal.domain.pages.Page;
import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.content.internal.domain.pages.seo.SeoMeta;
import java.util.List;

/**
 * The storefront <strong>about</strong> page — its {@link #key() key} ({@code "about"}) and default, ordered
 * {@link Section}s (hero → mission → stats → values → journey → team → CTA). Served by
 * {@code GET /api/frontend/pages/about} until an admin saves an override.
 */
public final class AboutPage extends Page {

    public static final String KEY = "about";

    @Override
    public String key() {
        return KEY;
    }

    @Override
    public List<Section> sections() {
        return List.of(AboutHero.defaults(), AboutMission.defaults(), AboutStats.defaults(), AboutValues.defaults(),
                AboutJourney.defaults(), AboutTeam.defaults(), AboutCta.defaults(),
                SeoMeta.of("About us",
                        "Who we are, what we promise, and what happens when an experience does not live up to it."));
    }
}
