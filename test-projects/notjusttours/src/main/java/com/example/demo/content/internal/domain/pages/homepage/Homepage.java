package com.example.demo.content.internal.domain.pages.homepage;

import com.example.demo.content.internal.domain.pages.Page;
import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.content.internal.domain.pages.Translations;
import com.example.demo.content.internal.domain.pages.seo.SeoMeta;
import java.util.List;

/**
 * The storefront home page — its {@link #key() key} and default ordered {@link Section}s. The defaults are served by
 * {@code GET /api/frontend/pages/home} until an admin saves an override. Add new sections to {@link #sections()} as they
 * are built (and register their record in {@code Section}'s {@code @JsonSubTypes}).
 */
public final class Homepage extends Page {

    public static final String KEY = "home";

    @Override
    public String key() {
        return KEY;
    }

    /**
     * In render order. {@link Destinations} and {@link TopSellers} sit where the storefront draws them — between the
     * how-it-works steps and the why-choose-us block — even though both are header-only: their tiles and cards are
     * catalogue data, not content. {@link SeoText} closes the page: a crawlable prose band carrying the phrases
     * travellers actually search for.
     */
    @Override
    public List<Section> sections() {
        return List.of(Hero.defaults(), Services.defaults(), HowItWorks.defaults(), Destinations.defaults(),
                TopSellers.defaults(), WhyChooseUs.defaults(), Testimonials.defaults(), FaqSection.defaults(),
                SeoText.defaults(), homeSeoMeta());
    }

    /**
     * The home page's search listing, keyword-first and in every storefront language — unlike the other pages'
     * {@link SeoMeta#of English-only} defaults. The homepage is the page that must rank for "Hurghada excursions" /
     * "Ausflüge Hurghada", and a German searcher shown an English snippet clicks the German competitor instead.
     */
    private static SeoMeta homeSeoMeta() {
        return new SeoMeta(SeoMeta.KEY, true,
                Translations.of("Hurghada Excursions, Egypt Day Trips & Transfers | not just tours",
                        "Ausflüge Hurghada, Tagestouren Ägypten & Transfers | not just tours",
                        "Экскурсии в Хургаде, туры по Египту и трансферы | not just tours",
                        "Escursioni a Hurghada, gite in Egitto e transfer | not just tours",
                        "Excursies Hurghada, dagtochten Egypte & transfers | not just tours",
                        "Wycieczki Hurghada, wycieczki po Egipcie i transfery | not just tours",
                        "Екскурсії в Хургаді, тури Єгиптом і трансфери | not just tours",
                        "Excursiones en Hurgada, viajes por Egipto y traslados | not just tours",
                        "Výlety Hurghada, výlety po Egyptě a transfery | not just tours",
                        "Excursii Hurghada, excursii în Egipt și transferuri | not just tours",
                        "Kirándulások Hurghada, egyiptomi túrák és transzferek | not just tours",
                        "Excursions à Hurghada, Égypte et transferts | not just tours"),
                Translations.of(
                        "Book Hurghada excursions and Egypt day trips: the Pyramids of Giza, Cairo, Luxor, Red Sea snorkelling and airport transfers — handpicked local tours with hotel pickup and instant confirmation.",
                        "Ausflüge in Hurghada & Ägypten buchen: Pyramiden von Gizeh, Kairo, Luxor, Schnorcheln im Roten Meer und Flughafentransfers — geprüfte lokale Touren mit Hotelabholung und sofortiger Bestätigung.",
                        "Бронируйте экскурсии в Хургаде и туры по Египту: пирамиды Гизы, Каир, Луксор, снорклинг в Красном море и трансферы из аэропорта — проверенные местные туры с мгновенным подтверждением.",
                        "Prenota escursioni a Hurghada e gite in Egitto: Piramidi di Giza, Il Cairo, Luxor, snorkeling nel Mar Rosso e transfer aeroportuali — tour locali selezionati con prelievo in hotel e conferma immediata.",
                        "Boek excursies in Hurghada en dagtochten in Egypte: de piramides van Gizeh, Caïro, Luxor, snorkelen in de Rode Zee en luchthaventransfers — geselecteerde lokale tours met directe bevestiging.",
                        "Rezerwuj wycieczki w Hurghadzie i po Egipcie: piramidy w Gizie, Kair, Luksor, snorkeling na Morzu Czerwonym i transfery lotniskowe — sprawdzone lokalne wycieczki z natychmiastowym potwierdzeniem.",
                        "Бронюйте екскурсії в Хургаді й тури Єгиптом: піраміди Гізи, Каїр, Луксор, снорклінг у Червоному морі та трансфери з аеропорту — перевірені місцеві тури з миттєвим підтвердженням.",
                        "Reserva excursiones en Hurgada y viajes por Egipto: pirámides de Guiza, El Cairo, Lúxor, esnórquel en el mar Rojo y traslados — tours locales seleccionados con confirmación inmediata.",
                        "Rezervujte výlety v Hurghadě a po Egyptě: pyramidy v Gíze, Káhira, Luxor, šnorchlování v Rudém moři a letištní transfery — prověřené místní výlety s okamžitým potvrzením.",
                        "Rezervă excursii în Hurghada și în Egipt: piramidele din Giza, Cairo, Luxor, snorkeling în Marea Roșie și transferuri de la aeroport — tururi locale verificate, cu confirmare instantanee.",
                        "Foglaljon kirándulásokat Hurghadán és Egyiptomban: a gízai piramisok, Kairó, Luxor, sznorkelezés a Vörös-tengeren és reptéri transzferek — ellenőrzött helyi túrák azonnali visszaigazolással.",
                        "Réservez des excursions à Hurghada et en Égypte : pyramides de Gizeh, Le Caire, Louxor, snorkeling en mer Rouge et transferts aéroport — des visites locales sélectionnées, confirmation instantanée."),
                null);
    }
}
