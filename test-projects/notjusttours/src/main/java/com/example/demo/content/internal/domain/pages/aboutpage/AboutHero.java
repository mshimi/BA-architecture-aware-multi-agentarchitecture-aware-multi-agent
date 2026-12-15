package com.example.demo.content.internal.domain.pages.aboutpage;

import com.example.demo.content.internal.domain.pages.Image;
import com.example.demo.content.internal.domain.pages.Link;
import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.content.internal.domain.pages.Translations;
import com.example.demo.shared.domain.i18n.Translated;

/**
 * The About page <strong>hero</strong> — its {@code eyebrow} / {@code heading} / {@code subheading}, two call-to-action
 * {@link Link}s and an optional {@link Image} background (null → the brand gradient). Stable {@link #key()} is
 * {@code "aboutHero"}; {@code visible} toggles it. {@link #defaults()} ships the copy in every storefront language.
 */
public record AboutHero(String key, boolean visible, Image background, Translated<String> eyebrow,
        Translated<String> heading, Translated<String> subheading, Link primaryCta, Link secondaryCta)
        implements Section {

    /** The stable section key for the about hero. */
    public static final String KEY = "aboutHero";

    /** The built-in default about hero — shown, no background image yet, copy in every language. */
    public static AboutHero defaults() {
        return new AboutHero(
                KEY,
                true,
                null,
                Translations.of("Our story",
                        "Unsere Geschichte",
                        "Наша история",
                        "La nostra storia",
                        "Ons verhaal",
                        "Nasza historia",
                        "Наша історія",
                        "Nuestra historia",
                        "Náš příběh",
                        "Povestea noastră",
                        "A mi történetünk",
                        "Notre histoire"),
                Translations.of("Local at heart, trusted by the world.",
                        "Lokal im Herzen, weltweit vertraut.",
                        "Местные в душе, признанные во всём мире.",
                        "Local nel cuore, apprezzati nel mondo.",
                        "Lokaal van hart, wereldwijd vertrouwd.",
                        "Lokalni sercem, cenieni na całym świecie.",
                        "Місцеві душею, визнані у всьому світі.",
                        "Locales de corazón, con la confianza del mundo.",
                        "Místní srdcem, důvěryhodní po celém světě.",
                        "Localnici în suflet, de încredere în toată lumea.",
                        "Szívünkben helyiek, világszerte megbízhatóak.",
                        "Locaux dans l'âme, la confiance du monde entier."),
                Translations.of(
                        "We're a team of Red Sea locals on a mission to turn every trip into a story worth telling — with handpicked experiences and people who genuinely care.",
                        "Wir sind ein Team von Einheimischen am Roten Meer mit der Mission, jede Reise in eine erzählenswerte Geschichte zu verwandeln – mit handverlesenen Erlebnissen und Menschen, denen es wirklich wichtig ist.",
                        "Мы команда местных жителей Красного моря, чья миссия — превратить каждое путешествие в историю, достойную рассказа, с тщательно отобранными впечатлениями и людьми, которым по-настоящему не всё равно.",
                        "Siamo un team di local del Mar Rosso con la missione di trasformare ogni viaggio in una storia da raccontare, con esperienze selezionate e persone a cui importa davvero.",
                        "We zijn een team van locals aan de Rode Zee met een missie: elke reis veranderen in een verhaal dat het vertellen waard is — met zorgvuldig gekozen ervaringen en mensen die echt om je geven.",
                        "Jesteśmy zespołem mieszkańców wybrzeża Morza Czerwonego z misją, by każdą podróż zamienić w historię wartą opowiedzenia — dzięki starannie wybranym atrakcjom i ludziom, którym naprawdę zależy.",
                        "Ми команда місцевих мешканців Червоного моря з місією перетворити кожну подорож на історію, варту розповіді, — із ретельно відібраними враженнями та людьми, яким справді не байдуже.",
                        "Somos un equipo de locales del Mar Rojo con la misión de convertir cada viaje en una historia que merece contarse, con experiencias seleccionadas y personas a las que de verdad les importa.",
                        "Jsme tým místních od Rudého moře s posláním proměnit každou cestu v příběh, který stojí za vyprávění — s pečlivě vybranými zážitky a lidmi, kterým na vás skutečně záleží.",
                        "Suntem o echipă de localnici de la Marea Roșie, cu misiunea de a transforma fiecare călătorie într-o poveste demnă de spus — cu experiențe atent alese și oameni cărora chiar le pasă.",
                        "A Vörös-tenger helyi lakosaiból álló csapat vagyunk, azzal a küldetéssel, hogy minden utazást elmesélésre érdemes történetté formáljunk — gondosan válogatott élményekkel és olyan emberekkel, akiknek tényleg fontos vagy.",
                        "Nous sommes une équipe de locaux de la mer Rouge avec pour mission de transformer chaque voyage en une histoire à raconter — avec des expériences triées sur le volet et des gens qui s'investissent vraiment."),
                new Link(Translations.of("Explore experiences",
                        "Erlebnisse entdecken",
                        "Смотреть впечатления",
                        "Scopri le esperienze",
                        "Ontdek ervaringen",
                        "Odkryj atrakcje",
                        "Переглянути враження",
                        "Descubre experiencias",
                        "Prozkoumat zážitky",
                        "Descoperă experiențele",
                        "Élmények felfedezése",
                        "Découvrir les expériences"), "/excursions", false),
                new Link(Translations.of("Meet the team",
                        "Das Team kennenlernen",
                        "Познакомиться с командой",
                        "Conosci il team",
                        "Ontmoet het team",
                        "Poznaj zespół",
                        "Знайомство з командою",
                        "Conoce al equipo",
                        "Poznejte tým",
                        "Cunoaște echipa",
                        "Ismerd meg a csapatot",
                        "Rencontrer l'équipe"), "#team", false));
    }
}
