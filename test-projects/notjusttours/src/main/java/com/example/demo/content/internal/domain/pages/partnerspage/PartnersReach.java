package com.example.demo.content.internal.domain.pages.partnerspage;

import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.content.internal.domain.pages.Translations;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.List;

/**
 * The four-figure reach band lifted over the hero seam — the numbers a prospective supplier is actually weighing.
 * Stable {@link #key()} is {@code "partnersReach"}.
 *
 * <p><strong>Captions only.</strong> The figures come from the company page's trust statistics, which is what keeps
 * this band from ever contradicting the homepage or an auth poster quoting the same counts. The order is fixed —
 * travellers, reviews, average rating, live experiences — because each caption labels a specific figure.
 */
public record PartnersReach(String key, boolean visible, List<Translated<String>> captions) implements Section {

    /** The stable section key for the reach band. */
    public static final String KEY = "partnersReach";

    public PartnersReach {
        captions = captions == null ? List.of() : List.copyOf(captions);
    }

    /** The built-in default reach band — shown, the four captions the storefront shipped with. */
    public static PartnersReach defaults() {
        return new PartnersReach(KEY, true, List.of(
                Translations.of("Travellers", "Reisende", "Путешественники", "Viaggiatori", "Reizigers",
                        "Podróżni", "Мандрівники", "Viajeros", "Cestovatelé", "Călători", "Utazók", "Voyageurs"),
                Translations.of("Reviews", "Bewertungen", "Отзывы", "Recensioni", "Beoordelingen", "Opinie",
                        "Відгуки", "Reseñas", "Recenze", "Recenzii", "Értékelések", "Avis"),
                Translations.of("Average rating", "Durchschnittsbewertung", "Средняя оценка", "Valutazione media",
                        "Gemiddelde score", "Średnia ocena", "Середня оцінка", "Valoración media",
                        "Průměrné hodnocení", "Rating mediu", "Átlagos értékelés", "Note moyenne"),
                Translations.of("Experiences live", "Aktive Erlebnisse", "Активных впечатлений",
                        "Esperienze attive", "Actieve ervaringen", "Aktywnych atrakcji", "Активних вражень",
                        "Experiencias activas", "Aktivních zážitků", "Experiențe active", "Aktív élmények",
                        "Expériences en ligne")));
    }
}
