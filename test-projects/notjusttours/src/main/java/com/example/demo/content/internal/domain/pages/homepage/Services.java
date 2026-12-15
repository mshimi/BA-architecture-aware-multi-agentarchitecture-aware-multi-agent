package com.example.demo.content.internal.domain.pages.homepage;

import com.example.demo.content.internal.domain.pages.Link;
import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.content.internal.domain.pages.Translations;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.List;

/**
 * The home page <strong>services</strong> section — section {@code eyebrow} / {@code heading} / {@code subheading}
 * plus a list of {@link ServiceCard}s. Its stable {@link #key()} is {@code "services"}; the whole section toggles via
 * {@code visible}; each card toggles independently and the list is freely add / remove / reorder at runtime.
 * {@link #defaults()} ships the built-in content in every language (images left {@code null} for an admin to set).
 */
public record Services(String key, boolean visible, Translated<String> eyebrow, Translated<String> heading,
        Translated<String> subheading, List<ServiceCard> cards) implements Section {

    /** The stable section key for the services block. */
    public static final String KEY = "services";

    /** The built-in default services section — shown, three cards, copy in every language, images unset. */
    public static Services defaults() {
        return new Services(
                KEY,
                true,
                Translations.of("What we offer",
                        "Unser Angebot",
                        "Что мы предлагаем",
                        "Cosa offriamo",
                        "Wat we bieden",
                        "Co oferujemy",
                        "Що ми пропонуємо",
                        "Lo que ofrecemos",
                        "Co nabízíme",
                        "Ce oferim",
                        "Amit kínálunk",
                        "Ce que nous offrons"),
                Translations.of("Everything for your trip",
                        "Alles für Ihre Reise",
                        "Всё для вашей поездки",
                        "Tutto per il tuo viaggio",
                        "Alles voor je reis",
                        "Wszystko na Twoją podróż",
                        "Все для вашої подорожі",
                        "Todo para tu viaje",
                        "Vše pro vaši cestu",
                        "Tot ce ai nevoie pentru călătoria ta",
                        "Minden az utazásodhoz",
                        "Tout pour votre voyage"),
                Translations.of("Excursions, transfers and private tours — all in one place.",
                        "Ausflüge, Transfers und Privattouren – alles an einem Ort.",
                        "Экскурсии, трансферы и частные туры — всё в одном месте.",
                        "Escursioni, transfer e tour privati — tutto in un unico posto.",
                        "Excursies, transfers en privétours — alles op één plek.",
                        "Wycieczki, transfery i tury prywatne — wszystko w jednym miejscu.",
                        "Екскурсії, трансфери та приватні тури — усе в одному місці.",
                        "Excursiones, traslados y tours privados: todo en un solo lugar.",
                        "Výlety, transfery a soukromé túry — vše na jednom místě.",
                        "Excursii, transferuri și tururi private — toate într-un singur loc.",
                        "Kirándulások, transzferek és privát túrák — mind egy helyen.",
                        "Excursions, transferts et visites privées — tout au même endroit."),
                List.of(
                        card("/excursions",
                                Translations.of("Browse excursions", "Ausflüge entdecken", "Смотреть экскурсии",
                                        "Scopri le escursioni", "Bekijk excursies", "Przeglądaj wycieczki",
                                        "Переглянути екскурсії", "Ver excursiones", "Procházet výlety",
                                        "Vezi excursiile", "Kirándulások böngészése", "Voir les excursions"),
                                Translations.of("Day excursions", "Tagesausflüge", "Дневные экскурсии",
                                        "Escursioni giornaliere", "Dagexcursies", "Wycieczki jednodniowe",
                                        "Одноденні екскурсії", "Excursiones de un día", "Celodenní výlety",
                                        "Excursii de o zi", "Napi kirándulások", "Excursions à la journée"),
                                Translations.of("Guided day trips to the Red Sea's top sights.",
                                        "Geführte Tagestouren zu den Highlights des Roten Meeres.",
                                        "Экскурсии с гидом к лучшим местам Красного моря.",
                                        "Gite di un giorno guidate alle attrazioni top del Mar Rosso.",
                                        "Begeleide dagtrips naar de topbezienswaardigheden van de Rode Zee.",
                                        "Wycieczki z przewodnikiem do najlepszych atrakcji Morza Czerwonego.",
                                        "Одноденні тури з гідом до найкращих місць Червоного моря.",
                                        "Excursiones de un día con guía a los mejores lugares del Mar Rojo.",
                                        "Celodenní výlety s průvodcem za nejlepšími místy Rudého moře.",
                                        "Excursii de o zi cu ghid către cele mai frumoase locuri de la Marea Roșie.",
                                        "Vezetett napi túrák a Vörös-tenger legszebb látnivalóihoz.",
                                        "Excursions guidées d'une journée vers les meilleurs sites de la mer Rouge.")),
                        card("/transfers",
                                Translations.of("Book a transfer", "Transfer buchen", "Забронировать трансфер",
                                        "Prenota un transfer", "Boek een transfer", "Zarezerwuj transfer",
                                        "Забронювати трансфер", "Reservar un traslado", "Rezervovat transfer",
                                        "Rezervă un transfer", "Transzfer foglalása", "Réserver un transfert"),
                                Translations.of("Airport transfers", "Flughafentransfers", "Трансферы из аэропорта",
                                        "Transfer aeroportuali", "Luchthaventransfers", "Transfery lotniskowe",
                                        "Трансфери з аеропорту", "Traslados al aeropuerto", "Letištní transfery",
                                        "Transferuri aeroport", "Reptéri transzferek", "Transferts aéroport"),
                                Translations.of("Reliable door-to-door rides, on time every time.",
                                        "Zuverlässige Fahrten von Tür zu Tür, immer pünktlich.",
                                        "Надёжные поездки от двери до двери, всегда вовремя.",
                                        "Trasferimenti porta a porta affidabili, sempre puntuali.",
                                        "Betrouwbare ritten van deur tot deur, altijd op tijd.",
                                        "Niezawodne przejazdy od drzwi do drzwi, zawsze na czas.",
                                        "Надійні поїздки від дверей до дверей, завжди вчасно.",
                                        "Traslados puerta a puerta fiables, siempre puntuales.",
                                        "Spolehlivé jízdy ode dveří ke dveřím, vždy včas.",
                                        "Curse fiabile din ușă în ușă, mereu la timp.",
                                        "Megbízható háztól házig fuvarok, mindig időben.",
                                        "Trajets porte à porte fiables, toujours à l'heure.")),
                        // Not "/private-tours": no such route exists, so the card shipped as a dead link. A private
                        // tour is an excursion TYPE, and the listing already filters on it.
                        card("/excursions?type=PRIVATE",
                                Translations.of("Explore private tours", "Privattouren entdecken",
                                        "Смотреть частные туры", "Scopri i tour privati", "Ontdek privétours",
                                        "Odkryj tury prywatne", "Переглянути приватні тури",
                                        "Descubre los tours privados", "Prozkoumat soukromé túry",
                                        "Descoperă tururile private", "Privát túrák felfedezése",
                                        "Découvrir les visites privées"),
                                Translations.of("Private tours", "Privattouren", "Частные туры", "Tour privati",
                                        "Privétours", "Tury prywatne", "Приватні тури", "Tours privados",
                                        "Soukromé túry", "Tururi private", "Privát túrák", "Visites privées"),
                                Translations.of("Your own guide and pace, tailored to you.",
                                        "Ihr eigener Guide und Ihr Tempo, ganz nach Ihren Wünschen.",
                                        "Личный гид и свой темп — всё под вас.",
                                        "Guida privata e ritmo tuo, su misura per te.",
                                        "Je eigen gids en tempo, helemaal op maat.",
                                        "Własny przewodnik i tempo, dopasowane do Ciebie.",
                                        "Власний гід і темп, підлаштовані під вас.",
                                        "Tu propio guía y ritmo, a tu medida.",
                                        "Vlastní průvodce a tempo, šité na míru.",
                                        "Ghidul și ritmul tău, adaptate ție.",
                                        "Saját idegenvezető és tempó, rád szabva.",
                                        "Votre guide et votre rythme, sur mesure."))));
    }

    /** A visible default card — no image yet, an internal CTA {@code link} to {@code href}, and its title / description. */
    private static ServiceCard card(String href, Translated<String> linkLabel, Translated<String> title,
            Translated<String> description) {
        return new ServiceCard(true, null, new Link(linkLabel, href, false), title, description);
    }
}
