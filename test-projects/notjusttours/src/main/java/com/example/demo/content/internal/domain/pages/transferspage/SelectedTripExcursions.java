package com.example.demo.content.internal.domain.pages.transferspage;

import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.content.internal.domain.pages.Translations;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.List;
import java.util.UUID;

/**
 * A curated <strong>trip excursions</strong> rail — an editable section header ({@code eyebrow} / {@code heading} /
 * {@code subheading}) plus a hand-picked list of {@code categoryIds}: references (by id) to {@code excursionref}
 * <em>categories</em>, at most {@link #MAX_CATEGORIES}.
 *
 * <p>Distinct from its sibling {@link SelectedTripCategories}, which renders the <em>categories themselves</em> as
 * tiles. Here the categories are only a <strong>filter</strong> and are never shown to the visitor: the storefront
 * feeds the pinned ids to the public live-excursions listing and renders the matching <em>excursions</em> as cards —
 * the same shape as the "similar excursions" rail on an excursion detail page.
 *
 * <p>The ids are stored as bare {@link UUID}s, so this section carries <strong>no code dependency</strong> on
 * {@code excursionref} (no module coupling) — exactly how {@code FaqSection} references FAQ ids.
 *
 * <p>Its stable {@link #key()} is {@code "tripExcursions"}. {@link #defaults()} ships city-tour header copy but
 * <strong>no pinned categories</strong> and {@code visible == false}: categories are admin-managed runtime data with
 * no compile-time ids, so an admin curates the list in the editor and toggles the rail on once it has content (with
 * nothing pinned the rail resolves no excursions and would render nothing).
 */
public record SelectedTripExcursions(String key, boolean visible, Translated<String> eyebrow,
        Translated<String> heading, Translated<String> subheading, Translated<String> viewAllLabel,
        List<UUID> categoryIds) implements Section {

    /** The stable section key for the trip-excursions rail. */
    public static final String KEY = "tripExcursions";

    /** The most categories a page may pin to this rail. */
    public static final int MAX_CATEGORIES = 12;

    public SelectedTripExcursions {
        categoryIds = categoryIds == null ? List.of() : List.copyOf(categoryIds);
        if (categoryIds.size() > MAX_CATEGORIES) {
            throw new IllegalArgumentException(
                    "A trip-excursions rail references at most " + MAX_CATEGORIES + " categories, got "
                            + categoryIds.size());
        }
    }

    /**
     * The built-in default — city-tour header copy in every language, no categories pinned yet, hidden until an admin
     * curates it. The copy is written for city tours because that is the intended first use of the rail: pairing an
     * airport transfer with a guided day in the city.
     */
    public static SelectedTripExcursions defaults() {
        return new SelectedTripExcursions(
                KEY,
                false, // hidden until an admin pins categories (runtime data — none can be pinned at build time)
                Translations.of("City tours",
                        "Städtetouren",
                        "Экскурсии по городу",
                        "Tour della città",
                        "Stadstours",
                        "Wycieczki po mieście",
                        "Екскурсії містом",
                        "Tours por la ciudad",
                        "Prohlídky města",
                        "Tururi în oraș",
                        "Városnézés",
                        "Visites de la ville"),
                Translations.of("Make a day of it in the city",
                        "Machen Sie einen ganzen Tag daraus",
                        "Проведите день в городе",
                        "Trascorri una giornata in città",
                        "Maak er een dag van in de stad",
                        "Spędź cały dzień w mieście",
                        "Проведіть день у місті",
                        "Aprovecha el día en la ciudad",
                        "Udělejte si ve městě celý den",
                        "Fă-ți o zi întreagă în oraș",
                        "Töltsd a napot a városban",
                        "Passez la journée en ville"),
                Translations.of(
                        "Guided city tours you can add to your transfer — landmarks, markets and local stories, with hotel pickup included.",
                        "Geführte Städtetouren, die Sie zu Ihrem Transfer hinzufügen können — Sehenswürdigkeiten, Märkte und lokale Geschichten, inklusive Hotelabholung.",
                        "Экскурсии по городу с гидом, которые можно добавить к трансферу: достопримечательности, рынки и местные истории, с трансфером от отеля.",
                        "Tour guidati della città da aggiungere al tuo transfer — monumenti, mercati e storie locali, con prelievo in hotel incluso.",
                        "Begeleide stadstours die je aan je transfer kunt toevoegen — bezienswaardigheden, markten en lokale verhalen, inclusief ophalen bij het hotel.",
                        "Wycieczki po mieście z przewodnikiem, które dodasz do swojego transferu — zabytki, targi i lokalne historie, z odbiorem z hotelu.",
                        "Екскурсії містом з гідом, які можна додати до трансферу — пам'ятки, ринки та місцеві історії, із заїздом до готелю.",
                        "Tours guiados por la ciudad que puedes añadir a tu traslado: monumentos, mercados e historias locales, con recogida en el hotel.",
                        "Prohlídky města s průvodcem, které si můžete přidat k transferu — památky, tržnice a místní příběhy, včetně vyzvednutí v hotelu.",
                        "Tururi ghidate în oraș pe care le poți adăuga transferului tău — obiective, piețe și povești locale, cu preluare de la hotel.",
                        "Idegenvezetős városnéző túrák, amelyeket a transzferedhez adhatsz — nevezetességek, piacok és helyi történetek, szállodai felvétellel.",
                        "Des visites guidées de la ville à ajouter à votre transfert — monuments, marchés et histoires locales, avec prise en charge à l'hôtel."),
                Translations.of("View all", "Alle ansehen", "Смотреть все", "Vedi tutte", "Bekijk alles",
                        "Zobacz wszystkie", "Переглянути всі", "Ver todas", "Zobrazit vše", "Vezi toate",
                        "Összes megtekintése", "Tout voir"),
                List.of()); // no categories pinned by default — the admin picks them in the page editor
    }
}
