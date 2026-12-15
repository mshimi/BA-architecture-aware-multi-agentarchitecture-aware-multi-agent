package com.example.demo.content.internal.domain.pages.homepage;

import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.content.internal.domain.pages.Translations;
import com.example.demo.shared.domain.i18n.Translated;

/**
 * The home page <strong>destinations</strong> band — the header over the resort-town tiles. Stable {@link #key()} is
 * {@code "destinations"}.
 *
 * <p>Header only: the tiles themselves are catalogue data (the cities that have live excursions, with their counts),
 * so there is nothing here to curate — what an admin could not change was the wording around them, which asks the
 * visitor a question ("Where are you staying?") that a different market might phrase differently.
 *
 * <p>{@code countSuffix} is the word after the number on a tile and {@code exploreLabel} the link out of one; both
 * were literals in the component while the band's own heading was too.
 */
public record Destinations(String key, boolean visible, Translated<String> eyebrow, Translated<String> heading,
        Translated<String> subheading, Translated<String> countSuffix, Translated<String> exploreLabel)
        implements Section {

    /** The stable section key for the destinations band. */
    public static final String KEY = "destinations";

    /** The built-in default destinations header — shown, copy in every language. */
    public static Destinations defaults() {
        return new Destinations(
                KEY,
                true,
                Translations.of("Top destinations", "Top-Reiseziele", "Популярные направления",
                        "Destinazioni top", "Topbestemmingen", "Najlepsze kierunki", "Популярні напрямки",
                        "Destinos destacados", "Top destinace", "Destinații de top", "Top úti célok",
                        "Destinations phares"),
                Translations.of("Where are you staying?", "Wo wohnst du?", "Где вы остановились?", "Dove alloggi?",
                        "Waar verblijf je?", "Gdzie się zatrzymałeś?", "Де ви зупинилися?", "¿Dónde te alojas?",
                        "Kde bydlíte?", "Unde stai?", "Hol szállsz meg?", "Où logez-vous ?"),
                Translations.of("Pick your resort town and discover the best things to do nearby.",
                        "Wähle deinen Urlaubsort und entdecke die besten Aktivitäten in der Nähe.",
                        "Выберите курорт и откройте лучшие занятия поблизости.",
                        "Scegli la tua località e scopri le cose migliori da fare nei dintorni.",
                        "Kies je vakantieplaats en ontdek het beste in de buurt.",
                        "Wybierz swój kurort i odkryj najlepsze atrakcje w pobliżu.",
                        "Оберіть курорт і відкрийте найкраще поруч.",
                        "Elige tu localidad y descubre lo mejor que hacer cerca.",
                        "Vyberte si své letovisko a objevte to nejlepší v okolí.",
                        "Alege stațiunea și descoperă cele mai bune activități din apropiere.",
                        "Válaszd ki az üdülőhelyed, és fedezd fel a legjobb programokat a közelben.",
                        "Choisissez votre station et découvrez les meilleures activités à proximité."),
                Translations.of("experiences", "Erlebnisse", "впечатлений", "esperienze", "ervaringen", "atrakcji",
                        "вражень", "experiencias", "zážitků", "experiențe", "élmény", "expériences"),
                Translations.of("Explore", "Entdecken", "Смотреть", "Esplora", "Ontdek", "Odkryj", "Переглянути",
                        "Explorar", "Prozkoumat", "Explorează", "Felfedezés", "Explorer"));
    }
}
