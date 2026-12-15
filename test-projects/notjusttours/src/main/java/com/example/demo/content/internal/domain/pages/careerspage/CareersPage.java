package com.example.demo.content.internal.domain.pages.careerspage;

import com.example.demo.content.internal.domain.pages.Page;
import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.content.internal.domain.pages.seo.SeoMeta;
import java.util.List;

/**
 * The storefront <strong>careers</strong> page — its {@link #key() key} ({@code "careers"}) and default, ordered
 * {@link Section}s (hero → values → perks → open roles → hiring process → closing card). Served by
 * {@code GET /api/frontend/pages/careers} until an admin saves an override.
 *
 * <p>The one page here whose content genuinely changes on someone else's schedule: an opening closes the week it is
 * filled. Having it need a deploy was the worst fit of any page in the storefront.
 */
public final class CareersPage extends Page {

    public static final String KEY = "careers";

    @Override
    public String key() {
        return KEY;
    }

    @Override
    public List<Section> sections() {
        return List.of(CareersHero.defaults(), CareersValues.defaults(), CareersPerks.defaults(),
                CareersRoles.defaults(), CareersHiring.defaults(), CareersCta.defaults(),
                SeoMeta.of("Careers",
                        "Nothing open right now — but tell us what you would do here and we will read it."));
    }
}
