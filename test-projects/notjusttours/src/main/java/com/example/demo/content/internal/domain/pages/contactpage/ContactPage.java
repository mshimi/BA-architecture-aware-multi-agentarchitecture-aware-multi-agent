package com.example.demo.content.internal.domain.pages.contactpage;

import com.example.demo.content.internal.domain.pages.Page;
import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.content.internal.domain.pages.seo.SeoMeta;
import java.util.List;

/**
 * The storefront <strong>contact</strong> page — its {@link #key() key} ({@code "contact"}) and default, ordered
 * {@link Section}s (hero → channel cards → form copy → help-centre card → hours → urgent-travel card). Served by
 * {@code GET /api/frontend/pages/contact} until an admin saves an override.
 *
 * <p>Six sections rather than one, so the sidebar cards can be hidden individually: a company that does not run
 * 24/7 cover, or that would rather not deflect to the help centre, turns off that card instead of editing around it.
 */
public final class ContactPage extends Page {

    public static final String KEY = "contact";

    @Override
    public String key() {
        return KEY;
    }

    @Override
    public List<Section> sections() {
        return List.of(ContactHero.defaults(), ContactChannels.defaults(), ContactForm.defaults(),
                ContactHelp.defaults(), ContactHours.defaults(), ContactUrgent.defaults(),
                SeoMeta.of("Contact us",
                        "Talk to a real person about your booking, a transfer or an excursion — on WhatsApp, by phone or by email."));
    }
}
