package com.example.demo.content.internal.domain.pages.homepage;

import com.example.demo.content.internal.domain.pages.Image;
import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.content.internal.domain.pages.Translations;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.List;

/**
 * The home page <strong>hero</strong> section — the headline banner, and the first typed {@link Section}. Its stable
 * {@link #key()} is {@code "hero"}; {@code visible} toggles it; the {@code background} is a reusable {@link Image}; the
 * copy — {@code eyebrow} / {@code headline} / {@code subheadline} and the {@code highlights} trust badges — is
 * {@link Translated} across every storefront language. {@link #defaults()} is the built-in content, filled for all
 * languages; an admin edit overrides it.
 */
public record Hero(String key, boolean visible, Image background, Translated<String> eyebrow,
        Translated<String> headline, Translated<String> subheadline, List<Translated<String>> highlights)
        implements Section {

    /** The stable section key for the hero. */
    public static final String KEY = "hero";

    /** The built-in default hero — shown, no background image yet, copy in every language. */
    public static Hero defaults() {
        return new Hero(
                KEY,
                true,
                null, // no background image until an admin picks one
                Translations.of("Your Red Sea adventure starts here",
                        "Ihr Rotes-Meer-Abenteuer beginnt hier",
                        "Ваше приключение на Красном море начинается здесь",
                        "La tua avventura sul Mar Rosso inizia qui",
                        "Jouw Rode Zee-avontuur begint hier",
                        "Twoja przygoda nad Morzem Czerwonym zaczyna się tutaj",
                        "Ваша пригода на Червоному морі починається тут",
                        "Tu aventura en el Mar Rojo comienza aquí",
                        "Vaše dobrodružství u Rudého moře začíná zde",
                        "Aventura ta la Marea Roșie începe aici",
                        "A vörös-tengeri kalandod itt kezdődik",
                        "Votre aventure en mer Rouge commence ici"),
                Translations.of("Not just tours. Unforgettable experiences.",
                        "Nicht nur Touren. Unvergessliche Erlebnisse.",
                        "Не просто туры. Незабываемые впечатления.",
                        "Non solo tour. Esperienze indimenticabili.",
                        "Niet zomaar tours. Onvergetelijke ervaringen.",
                        "Nie tylko wycieczki. Niezapomniane wrażenia.",
                        "Не просто тури. Незабутні враження.",
                        "No solo tours. Experiencias inolvidables.",
                        "Nejen výlety. Nezapomenutelné zážitky.",
                        "Nu doar tururi. Experiențe de neuitat.",
                        "Nem csak túrák. Felejthetetlen élmények.",
                        "Pas seulement des excursions. Des expériences inoubliables."),
                Translations.of(
                        "Discover handpicked excursions and reliable transfers, booked in seconds with trusted local guides.",
                        "Entdecken Sie handverlesene Ausflüge und zuverlässige Transfers – in Sekunden gebucht, mit vertrauenswürdigen lokalen Guides.",
                        "Откройте для себя тщательно отобранные экскурсии и надёжные трансферы — бронирование за секунды с проверенными местными гидами.",
                        "Scopri escursioni selezionate e transfer affidabili, prenotati in pochi secondi con guide locali di fiducia.",
                        "Ontdek zorgvuldig geselecteerde excursies en betrouwbare transfers, in seconden geboekt met vertrouwde lokale gidsen.",
                        "Odkryj starannie wybrane wycieczki i niezawodne transfery, zarezerwowane w kilka sekund z zaufanymi lokalnymi przewodnikami.",
                        "Відкрийте для себе ретельно відібрані екскурсії та надійні трансфери — бронювання за секунди з перевіреними місцевими гідами.",
                        "Descubre excursiones seleccionadas y traslados fiables, reservados en segundos con guías locales de confianza.",
                        "Objevte pečlivě vybrané výlety a spolehlivé transfery, rezervované během několika sekund s důvěryhodnými místními průvodci.",
                        "Descoperă excursii atent selectate și transferuri de încredere, rezervate în câteva secunde cu ghizi locali de încredere.",
                        "Fedezz fel gondosan válogatott kirándulásokat és megbízható transzfereket, másodpercek alatt lefoglalva megbízható helyi idegenvezetőkkel.",
                        "Découvrez des excursions triées sur le volet et des transferts fiables, réservés en quelques secondes avec des guides locaux de confiance."),
                List.of(
                        Translations.of("Free cancellation", "Kostenlose Stornierung", "Бесплатная отмена",
                                "Cancellazione gratuita", "Gratis annuleren", "Bezpłatne anulowanie",
                                "Безкоштовне скасування", "Cancelación gratuita", "Zrušení zdarma", "Anulare gratuită",
                                "Ingyenes lemondás", "Annulation gratuite"),
                        Translations.of("Instant confirmation", "Sofortige Bestätigung", "Мгновенное подтверждение",
                                "Conferma immediata", "Directe bevestiging", "Natychmiastowe potwierdzenie",
                                "Миттєве підтвердження", "Confirmación inmediata", "Okamžité potvrzení",
                                "Confirmare instantanee", "Azonnali visszaigazolás", "Confirmation instantanée"),
                        Translations.of("Best-price promise", "Bestpreis-Garantie", "Гарантия лучшей цены",
                                "Garanzia del miglior prezzo", "Beste-prijsgarantie", "Gwarancja najlepszej ceny",
                                "Гарантія найкращої ціни", "Garantía del mejor precio", "Záruka nejlepší ceny",
                                "Garanția celui mai bun preț", "Legjobb ár garancia", "Garantie du meilleur prix"),
                        Translations.of("24/7 support", "Support rund um die Uhr", "Поддержка 24/7", "Assistenza 24/7",
                                "24/7 ondersteuning", "Wsparcie 24/7", "Підтримка 24/7", "Soporte 24/7", "Podpora 24/7",
                                "Asistență 24/7", "24/7 ügyfélszolgálat", "Assistance 24/7")));
    }
}
