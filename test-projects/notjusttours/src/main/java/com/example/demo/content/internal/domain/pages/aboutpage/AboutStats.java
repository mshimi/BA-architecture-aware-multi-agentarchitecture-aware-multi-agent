package com.example.demo.content.internal.domain.pages.aboutpage;

import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.content.internal.domain.pages.Translations;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.List;

/**
 * The About page <strong>stats band</strong> — a row of headline {@link Stat}s ({@code value} language-neutral,
 * {@code label} translatable). Stable {@link #key()} is {@code "aboutStats"}; {@link #defaults()} ships the labels in
 * every language.
 */
public record AboutStats(String key, boolean visible, List<Stat> stats) implements Section {

    /** The stable section key for the about stats band. */
    public static final String KEY = "aboutStats";

    /** One stat — {@code value} is language-neutral display text (e.g. {@code "50k+"}); {@code label} is translatable. */
    public record Stat(String value, Translated<String> label) {
    }

    /** The built-in default about stats — four figures, labels in every language. */
    /**
     * Ships <strong>hidden</strong>. The figures below are invented — 50k travellers, a 4.9 average, eight years
     * on the Red Sea — and the company began trading in 2026, so none of them can be corrected, only removed.
     * They also contradicted each other: this section claimed 250+ experiences while {@code CompanyStats} claimed
     * 300+ for the same catalogue.
     *
     * <p>The shape is kept rather than deleted, because there will be real numbers eventually and the layout is
     * already designed. When it comes back on, the values must be <em>computed</em> from live data. Every figure
     * here is a frozen string, which is why "8 years" was wrong and could never age.
     */
    public static AboutStats defaults() {
        return new AboutStats(
                KEY,
                false,
                List.of(
                        new Stat("50k+", Translations.of("Happy travellers", "Zufriedene Reisende",
                                "Довольных путешественников", "Viaggiatori felici", "Blije reizigers",
                                "Zadowolonych podróżnych", "Задоволених мандрівників", "Viajeros felices",
                                "Spokojených cestovatelů", "Călători mulțumiți", "Elégedett utazó",
                                "Voyageurs satisfaits")),
                        new Stat("4.9★", Translations.of("Average rating", "Durchschnittsbewertung", "Средняя оценка",
                                "Valutazione media", "Gemiddelde beoordeling", "Średnia ocena", "Середня оцінка",
                                "Valoración media", "Průměrné hodnocení", "Rating mediu", "Átlagos értékelés",
                                "Note moyenne")),
                        new Stat("8", Translations.of("Years on the Red Sea", "Jahre am Roten Meer",
                                "Лет на Красном море", "Anni sul Mar Rosso", "Jaar aan de Rode Zee",
                                "Lat nad Morzem Czerwonym", "Років на Червоному морі", "Años en el Mar Rojo",
                                "Let u Rudého moře", "Ani la Marea Roșie", "Év a Vörös-tengeren",
                                "Ans sur la mer Rouge")),
                        new Stat("250+", Translations.of("Handpicked experiences", "Handverlesene Erlebnisse",
                                "Тщательно отобранных впечатлений", "Esperienze selezionate",
                                "Zorgvuldig gekozen ervaringen", "Starannie wybranych atrakcji",
                                "Ретельно відібраних вражень", "Experiencias seleccionadas", "Pečlivě vybraných zážitků",
                                "Experiențe atent alese", "Gondosan válogatott élmény",
                                "Expériences triées sur le volet"))));
    }
}
