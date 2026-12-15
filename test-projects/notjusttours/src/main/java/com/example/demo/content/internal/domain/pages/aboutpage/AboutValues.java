package com.example.demo.content.internal.domain.pages.aboutpage;

import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.content.internal.domain.pages.Translations;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.List;

/**
 * The About page <strong>values</strong> grid — {@code eyebrow} / {@code heading} / {@code subheading} and a list of
 * {@link Value}s (each a frontend {@code icon} key + translatable {@code title} / {@code body}). Stable {@link #key()}
 * is {@code "aboutValues"}; each value toggles independently. {@link #defaults()} ships the copy in every language.
 */
public record AboutValues(String key, boolean visible, Translated<String> eyebrow, Translated<String> heading,
        Translated<String> subheading, List<Value> values) implements Section {

    /** The stable section key for the about values grid. */
    public static final String KEY = "aboutValues";

    /** One value — independently hideable, a frontend {@code icon} key (e.g. {@code "heart"}) + translatable copy. */
    public record Value(boolean visible, String icon, Translated<String> title, Translated<String> body) {
    }

    /** The built-in default about values — shown, four values, copy in every language. */
    public static AboutValues defaults() {
        return new AboutValues(
                KEY,
                true,
                Translations.of("What we stand for", "Wofür wir stehen", "За что мы стоим", "In cosa crediamo",
                        "Waar we voor staan", "Za czym się opowiadamy", "За що ми виступаємо", "Lo que defendemos",
                        "Za čím si stojíme", "Ce reprezentăm", "Amiben hiszünk", "Ce que nous défendons"),
                Translations.of("The values behind every trip", "Die Werte hinter jeder Reise",
                        "Ценности, стоящие за каждой поездкой", "I valori dietro ogni viaggio",
                        "De waarden achter elke reis", "Wartości stojące za każdą podróżą",
                        "Цінності, що стоять за кожною подорожжю", "Los valores detrás de cada viaje",
                        "Hodnoty za každou cestou", "Valorile din spatele fiecărei călătorii",
                        "Az értékek minden utazás mögött", "Les valeurs derrière chaque voyage"),
                Translations.of(
                        "Four principles that guide how we choose partners, treat guests, and run our business.",
                        "Vier Prinzipien, die bestimmen, wie wir Partner auswählen, Gäste behandeln und unser Geschäft führen.",
                        "Четыре принципа, определяющие, как мы выбираем партнёров, относимся к гостям и ведём дело.",
                        "Quattro principi che guidano come scegliamo i partner, trattiamo gli ospiti e gestiamo la nostra attività.",
                        "Vier principes die bepalen hoe we partners kiezen, gasten behandelen en onze zaak runnen.",
                        "Cztery zasady, które kierują tym, jak wybieramy partnerów, traktujemy gości i prowadzimy firmę.",
                        "Чотири принципи, що визначають, як ми обираємо партнерів, ставимося до гостей і ведемо справу.",
                        "Cuatro principios que guían cómo elegimos socios, tratamos a los huéspedes y llevamos nuestro negocio.",
                        "Čtyři principy, které určují, jak vybíráme partnery, jednáme s hosty a vedeme podnikání.",
                        "Patru principii care ne ghidează cum alegem partenerii, tratăm oaspeții și ne conducem afacerea.",
                        "Négy alapelv, amely meghatározza, hogyan választunk partnereket, bánunk a vendégekkel és visszük az üzletet.",
                        "Quatre principes qui guident notre choix des partenaires, notre accueil des clients et la conduite de notre activité."),
                List.of(
                        value("heart",
                                Translations.of("Genuine care", "Echte Fürsorge", "Искренняя забота", "Cura autentica",
                                        "Oprechte zorg", "Szczera troska", "Щира турбота", "Cuidado genuino",
                                        "Opravdová péče", "Grijă autentică", "Őszinte törődés", "Une attention sincère"),
                                Translations.of(
                                        "We treat every traveller like a friend visiting our home town — not a booking number.",
                                        "Wir behandeln jeden Reisenden wie einen Freund, der unsere Heimatstadt besucht – nicht wie eine Buchungsnummer.",
                                        "Мы относимся к каждому путешественнику как к другу, приехавшему в наш родной город, а не как к номеру брони.",
                                        "Trattiamo ogni viaggiatore come un amico in visita nella nostra città — non come un numero di prenotazione.",
                                        "We behandelen elke reiziger als een vriend die onze thuisstad bezoekt — niet als een boekingsnummer.",
                                        "Każdego podróżnego traktujemy jak przyjaciela odwiedzającego nasze miasto — a nie jak numer rezerwacji.",
                                        "Ми ставимося до кожного мандрівника як до друга, що завітав до нашого міста, а не як до номера броні.",
                                        "Tratamos a cada viajero como a un amigo que visita nuestra ciudad, no como un número de reserva.",
                                        "S každým cestovatelem jednáme jako s přítelem na návštěvě našeho města — ne jako s číslem rezervace.",
                                        "Tratăm fiecare călător ca pe un prieten care ne vizitează orașul — nu ca pe un număr de rezervare.",
                                        "Minden utazót úgy kezelünk, mint egy barátot, aki a városunkba látogat — nem mint foglalási számot.",
                                        "Nous traitons chaque voyageur comme un ami qui visite notre ville — pas comme un numéro de réservation.")),
                        value("shield",
                                Translations.of("Honest & vetted", "Ehrlich & geprüft", "Честно и проверено",
                                        "Onesti e verificati", "Eerlijk & gecontroleerd", "Uczciwie i sprawdzone",
                                        "Чесно й перевірено", "Honestos y verificados", "Poctivě a prověřeně",
                                        "Onest și verificat", "Őszinte és ellenőrzött", "Honnête et vérifié"),
                                Translations.of(
                                        "Every partner is checked in person and held to our standards, or they don't make the cut.",
                                        "Jeder Partner wird persönlich geprüft und an unseren Standards gemessen – sonst kommt er nicht infrage.",
                                        "Каждого партнёра мы проверяем лично и держим на уровне наших стандартов, иначе он не проходит отбор.",
                                        "Ogni partner è controllato di persona e tenuto ai nostri standard, altrimenti non viene selezionato.",
                                        "Elke partner wordt persoonlijk gecontroleerd en aan onze normen gehouden, of ze vallen af.",
                                        "Każdy partner jest sprawdzany osobiście i musi spełniać nasze standardy, inaczej nie przechodzi.",
                                        "Кожного партнера ми перевіряємо особисто та тримаємо на рівні наших стандартів, інакше він не проходить.",
                                        "Cada socio se comprueba en persona y debe cumplir nuestros estándares, o no pasa el corte.",
                                        "Každý partner je osobně prověřen a musí splnit naše standardy, jinak neprojde.",
                                        "Fiecare partener este verificat personal și trebuie să respecte standardele noastre, altfel nu trece.",
                                        "Minden partnert személyesen ellenőrzünk, és a normáinkhoz mérünk — különben nem fér bele.",
                                        "Chaque partenaire est vérifié en personne et tenu à nos standards, sinon il n'est pas retenu.")),
                        value("users",
                                Translations.of("Local & independent", "Lokal & unabhängig", "Местные и независимые",
                                        "Local e indipendenti", "Lokaal & onafhankelijk", "Lokalni i niezależni",
                                        "Місцеві та незалежні", "Locales e independientes", "Místní a nezávislí",
                                        "Locali și independenți", "Helyi és független", "Locaux et indépendants"),
                                Translations.of(
                                        "Still guide-owned and rooted in the Red Sea community we come from.",
                                        "Weiterhin in Guide-Hand und verwurzelt in der Rotes-Meer-Gemeinschaft, aus der wir kommen.",
                                        "По-прежнему принадлежим гидам и укоренены в сообществе Красного моря, откуда мы родом.",
                                        "Ancora di proprietà delle guide e radicati nella comunità del Mar Rosso da cui veniamo.",
                                        "Nog steeds in handen van gidsen en geworteld in de Rode Zee-gemeenschap waar we vandaan komen.",
                                        "Wciąż należymy do przewodników i jesteśmy zakorzenieni w społeczności Morza Czerwonego, z której pochodzimy.",
                                        "Досі належимо гідам і вкорінені у спільноті Червоного моря, звідки ми родом.",
                                        "Seguimos siendo propiedad de guías y arraigados en la comunidad del Mar Rojo de la que venimos.",
                                        "Stále patříme průvodcům a jsme zakořeněni v komunitě Rudého moře, odkud pocházíme.",
                                        "Încă deținuți de ghizi și înrădăcinați în comunitatea de la Marea Roșie din care venim.",
                                        "Továbbra is idegenvezetők tulajdonában, a Vörös-tenger közösségében gyökerezve, ahonnan származunk.",
                                        "Toujours détenus par des guides et ancrés dans la communauté de la mer Rouge dont nous venons.")),
                        value("leaf",
                                Translations.of("Responsible travel", "Verantwortungsvolles Reisen",
                                        "Ответственные путешествия", "Viaggi responsabili", "Verantwoord reizen",
                                        "Odpowiedzialne podróże", "Відповідальні подорожі", "Viajes responsables",
                                        "Zodpovědné cestování", "Călătorii responsabile", "Felelős utazás",
                                        "Voyage responsable"),
                                Translations.of(
                                        "We protect the reefs and support the people who make each trip special.",
                                        "Wir schützen die Riffe und unterstützen die Menschen, die jede Reise besonders machen.",
                                        "Мы защищаем рифы и поддерживаем людей, которые делают каждую поездку особенной.",
                                        "Proteggiamo le barriere coralline e sosteniamo le persone che rendono speciale ogni viaggio.",
                                        "We beschermen de riffen en steunen de mensen die elke reis bijzonder maken.",
                                        "Chronimy rafy i wspieramy ludzi, którzy sprawiają, że każda podróż jest wyjątkowa.",
                                        "Ми захищаємо рифи й підтримуємо людей, які роблять кожну подорож особливою.",
                                        "Protegemos los arrecifes y apoyamos a las personas que hacen especial cada viaje.",
                                        "Chráníme útesy a podporujeme lidi, kteří dělají každou cestu výjimečnou.",
                                        "Protejăm recifele și sprijinim oamenii care fac fiecare călătorie specială.",
                                        "Védjük a zátonyokat, és támogatjuk azokat, akik minden utazást különlegessé tesznek.",
                                        "Nous protégeons les récifs et soutenons les gens qui rendent chaque voyage spécial."))));
    }

    private static Value value(String icon, Translated<String> title, Translated<String> body) {
        return new Value(true, icon, title, body);
    }
}
