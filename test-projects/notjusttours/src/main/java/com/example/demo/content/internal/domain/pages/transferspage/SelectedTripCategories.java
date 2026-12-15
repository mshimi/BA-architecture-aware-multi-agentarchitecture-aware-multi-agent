package com.example.demo.content.internal.domain.pages.transferspage;

import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.content.internal.domain.pages.Translations;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.List;
import java.util.UUID;

/**
 * A curated <strong>trip categories</strong> band — an editable section header ({@code eyebrow} / {@code heading} /
 * {@code subheading}) plus a hand-picked list of {@code categoryIds}: references (by id, in display order) to
 * {@code excursionref} <em>categories</em>, at most {@link #MAX_CATEGORIES}. Modelled on the home page
 * {@code FaqSection}: this section only picks <em>which</em> categories appear and in what order — the category name /
 * slug / cover image live in the {@code excursionref} module and are resolved by the storefront at render time.
 *
 * <p>The ids are stored as bare {@link UUID}s, so this section carries <strong>no code dependency</strong> on
 * {@code excursionref} (no module coupling) — exactly how {@code FaqSection} references FAQ ids.
 *
 * <p>Its stable {@link #key()} is {@code "tripCategories"}. {@link #defaults()} ships the header copy but
 * <strong>no pinned categories</strong> and {@code visible == false}: categories are admin-managed runtime data with no
 * compile-time ids, so an admin curates the list in the editor and toggles the band on once it has content (an empty
 * band would render nothing useful).
 */
public record SelectedTripCategories(String key, boolean visible, Translated<String> eyebrow,
        Translated<String> heading, Translated<String> subheading, List<UUID> categoryIds) implements Section {

    /** The stable section key for the trip-categories band. */
    public static final String KEY = "tripCategories";

    /** The most categories a page may pin to this band. */
    public static final int MAX_CATEGORIES = 12;

    public SelectedTripCategories {
        categoryIds = categoryIds == null ? List.of() : List.copyOf(categoryIds);
        if (categoryIds.size() > MAX_CATEGORIES) {
            throw new IllegalArgumentException(
                    "A trip-categories band references at most " + MAX_CATEGORIES + " categories, got "
                            + categoryIds.size());
        }
    }

    /** The built-in default — header in every language, no categories pinned yet, hidden until an admin curates it. */
    public static SelectedTripCategories defaults() {
        return new SelectedTripCategories(
                KEY,
                false, // hidden until an admin picks categories (runtime data — none can be pinned at build time)
                Translations.of("Popular categories",
                        "Beliebte Kategorien",
                        "Популярные категории",
                        "Categorie popolari",
                        "Populaire categorieën",
                        "Popularne kategorie",
                        "Популярні категорії",
                        "Categorías populares",
                        "Oblíbené kategorie",
                        "Categorii populare",
                        "Népszerű kategóriák",
                        "Catégories populaires"),
                Translations.of("Turn your transfer into a trip",
                        "Machen Sie aus Ihrem Transfer ein Erlebnis",
                        "Превратите трансфер в путешествие",
                        "Trasforma il tuo transfer in un'avventura",
                        "Maak van je transfer een uitje",
                        "Zamień swój transfer w wycieczkę",
                        "Перетворіть трансфер на подорож",
                        "Convierte tu traslado en una experiencia",
                        "Proměňte svůj transfer ve výlet",
                        "Transformă-ți transferul într-o călătorie",
                        "Változtasd a transzfered kalanddá",
                        "Transformez votre transfert en escapade"),
                Translations.of(
                        "Browse our most-loved excursion categories and add an unforgettable day out to your journey.",
                        "Entdecken Sie unsere beliebtesten Ausflugskategorien und fügen Sie Ihrer Reise einen unvergesslichen Tag hinzu.",
                        "Выбирайте самые любимые категории экскурсий и добавьте к поездке незабываемый день.",
                        "Sfoglia le nostre categorie di escursioni più amate e aggiungi al tuo viaggio una giornata indimenticabile.",
                        "Ontdek onze populairste excursiecategorieën en voeg een onvergetelijke dag toe aan je reis.",
                        "Przeglądaj nasze najbardziej lubiane kategorie wycieczek i dodaj do swojej podróży niezapomniany dzień.",
                        "Обирайте наші найулюбленіші категорії екскурсій і додайте до подорожі незабутній день.",
                        "Explora nuestras categorías de excursiones más populares y añade a tu viaje un día inolvidable.",
                        "Procházejte naše nejoblíbenější kategorie výletů a přidejte si k cestě nezapomenutelný den.",
                        "Răsfoiește cele mai îndrăgite categorii de excursii și adaugă călătoriei tale o zi de neuitat.",
                        "Böngéssz legkedveltebb kirándulás-kategóriáink között, és tegyél egy felejthetetlen napot az utazásodhoz.",
                        "Parcourez nos catégories d'excursions préférées et ajoutez une journée inoubliable à votre voyage."),
                List.of()); // no categories pinned by default — the admin picks them in the page editor
    }
}
