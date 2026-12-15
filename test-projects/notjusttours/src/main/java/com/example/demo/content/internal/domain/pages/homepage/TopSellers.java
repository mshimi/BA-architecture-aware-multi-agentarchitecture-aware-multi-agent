package com.example.demo.content.internal.domain.pages.homepage;

import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.content.internal.domain.pages.Translations;
import com.example.demo.shared.domain.i18n.Translated;

/**
 * The home page <strong>bestsellers</strong> rail — the header over the top-selling excursion cards. Stable
 * {@link #key()} is {@code "topSellers"}.
 *
 * <p>Header only, like {@link Destinations}: which excursions appear is decided by what is actually selling, not by
 * an editor. What was stuck in the component was the claim made about them ("Loved by travellers") — the one part of
 * the band a marketing team would want to phrase for their own audience.
 */
public record TopSellers(String key, boolean visible, Translated<String> eyebrow, Translated<String> heading,
        Translated<String> subheading, Translated<String> viewAllLabel) implements Section {

    /** The stable section key for the bestsellers rail. */
    public static final String KEY = "topSellers";

    /** The built-in default bestsellers header — shown, copy in every language. */
    public static TopSellers defaults() {
        return new TopSellers(
                KEY,
                true,
                Translations.of("Bestsellers", "Bestseller", "Хиты продаж", "I più venduti", "Bestsellers",
                        "Bestsellery", "Хіти продажів", "Los más vendidos", "Nejprodávanější", "Cele mai vândute",
                        "Legkelendőbb", "Meilleures ventes"),
                Translations.of("Loved by travellers", "Von Reisenden geliebt", "Любимое путешественниками",
                        "Amate dai viaggiatori", "Geliefd bij reizigers", "Uwielbiane przez podróżnych",
                        "Улюблене мандрівниками", "Preferidas por los viajeros", "Oblíbené u cestovatelů",
                        "Îndrăgite de călători", "Az utazók kedvencei", "Plébiscitées par les voyageurs"),
                Translations.of("The experiences everyone's booking right now — handpicked and highly rated.",
                        "Die Erlebnisse, die gerade alle buchen – handverlesen und top bewertet.",
                        "Впечатления, которые бронируют прямо сейчас — отобранные вручную и с высокими оценками.",
                        "Le esperienze che tutti prenotano adesso — selezionate a mano e molto apprezzate.",
                        "De ervaringen die iedereen nu boekt — met de hand gekozen en hoog gewaardeerd.",
                        "Atrakcje, które wszyscy teraz rezerwują — starannie wybrane i wysoko oceniane.",
                        "Враження, які бронюють просто зараз — відібрані вручну та з високими оцінками.",
                        "Las experiencias que todos reservan ahora — seleccionadas a mano y muy valoradas.",
                        "Zážitky, které si teď rezervují všichni — ručně vybrané a skvěle hodnocené.",
                        "Experiențele pe care toată lumea le rezervă acum — alese cu grijă și foarte apreciate.",
                        "Az élmények, amiket most mindenki foglal — kézzel válogatva, kiváló értékeléssel.",
                        "Les expériences que tout le monde réserve en ce moment — triées sur le volet et très bien notées."),
                Translations.of("View all", "Alle ansehen", "Смотреть все", "Vedi tutte", "Bekijk alles",
                        "Zobacz wszystkie", "Переглянути всі", "Ver todas", "Zobrazit vše", "Vezi toate",
                        "Összes megtekintése", "Tout voir"));
    }
}
