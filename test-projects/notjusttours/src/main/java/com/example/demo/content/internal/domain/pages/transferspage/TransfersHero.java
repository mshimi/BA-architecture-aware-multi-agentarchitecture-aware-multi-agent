package com.example.demo.content.internal.domain.pages.transferspage;

import com.example.demo.content.internal.domain.pages.Image;
import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.content.internal.domain.pages.Translations;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.List;

/**
 * The transfers page <strong>hero</strong> — the navy headline banner at the top of {@code /transfers}. A stable
 * {@link #key()} of {@code "hero"}, a {@code visible} toggle, a reusable {@link Image} {@code background}, the
 * {@code eyebrow} / {@code headline} / {@code subheadline} copy, and the two {@code trustChips} shown under the search
 * bar — every text field {@link Translated} across all storefront languages. {@link #defaults()} is the built-in
 * content; an admin edit overrides it.
 *
 * <p>The search form (one-way / round trip, pickup / drop-off, date, passengers, extras) that sits inside this banner
 * stays in the frontend — it is functional / data-driven, not CMS-editable copy.
 */
public record TransfersHero(String key, boolean visible, Image background, Translated<String> eyebrow,
        Translated<String> headline, Translated<String> subheadline, List<Translated<String>> trustChips)
        implements Section {

    /** The stable section key for the transfers hero. */
    public static final String KEY = "hero";

    /** The built-in default hero — shown, no background image yet, copy in every language. */
    public static TransfersHero defaults() {
        return new TransfersHero(
                KEY,
                true,
                null, // no background image until an admin picks one (navy gradient until then)
                Translations.of("Airport & hotel transfers",
                        "Flughafen- & Hoteltransfers",
                        "Трансферы из аэропорта и отеля",
                        "Transfer aeroporto e hotel",
                        "Luchthaven- & hoteltransfers",
                        "Transfery z lotniska i hotelu",
                        "Трансфери з аеропорту та готелю",
                        "Traslados de aeropuerto y hotel",
                        "Transfery z letiště a hotelu",
                        "Transferuri aeroport și hotel",
                        "Reptéri és hotel transzferek",
                        "Transferts aéroport et hôtel"),
                Translations.of("Your ride is waiting the moment you land",
                        "Ihr Fahrer wartet, sobald Sie landen",
                        "Ваша машина ждёт, как только вы приземлитесь",
                        "Il tuo transfer ti aspetta appena atterri",
                        "Je rit staat klaar zodra je landt",
                        "Twój kierowca czeka, gdy tylko wylądujesz",
                        "Ваша поїздка чекає, щойно ви приземлитесь",
                        "Tu traslado te espera en cuanto aterrizas",
                        "Váš odvoz čeká, jakmile přistanete",
                        "Transferul tău te așteaptă din momentul în care aterizezi",
                        "A fuvarod vár, amint landolsz",
                        "Votre chauffeur vous attend dès l'atterrissage"),
                Translations.of(
                        "Private door-to-door transfers with a driver who meets you on arrival — no queues, no surprises.",
                        "Private Tür-zu-Tür-Transfers mit einem Fahrer, der Sie bei der Ankunft empfängt – keine Warteschlangen, keine Überraschungen.",
                        "Частные трансферы от двери до двери с водителем, который встречает вас по прибытии — без очередей и сюрпризов.",
                        "Transfer privati porta a porta con un autista che ti accoglie all'arrivo — niente code, nessuna sorpresa.",
                        "Privétransfers van deur tot deur met een chauffeur die je bij aankomst opwacht — geen rijen, geen verrassingen.",
                        "Prywatne transfery od drzwi do drzwi z kierowcą, który wita Cię po przylocie — bez kolejek, bez niespodzianek.",
                        "Приватні трансфери від дверей до дверей із водієм, який зустрічає вас після прильоту — без черг і несподіванок.",
                        "Traslados privados puerta a puerta con un conductor que te recibe a la llegada: sin colas, sin sorpresas.",
                        "Soukromé transfery ode dveří ke dveřím s řidičem, který vás přivítá při příletu — žádné fronty, žádná překvapení.",
                        "Transferuri private din ușă în ușă, cu un șofer care te întâmpină la sosire — fără cozi, fără surprize.",
                        "Privát ajtótól ajtóig transzferek sofőrrel, aki érkezéskor vár rád — sorban állás és meglepetések nélkül.",
                        "Transferts privés porte à porte avec un chauffeur qui vous accueille à l'arrivée — sans file d'attente, sans surprise."),
                List.of(
                        Translations.of("Flight tracking & free wait time",
                                "Flugverfolgung & kostenlose Wartezeit",
                                "Отслеживание рейса и бесплатное ожидание",
                                "Monitoraggio del volo e attesa gratuita",
                                "Vluchtvolging & gratis wachttijd",
                                "Śledzenie lotu i darmowy czas oczekiwania",
                                "Відстеження рейсу та безкоштовне очікування",
                                "Seguimiento del vuelo y espera gratuita",
                                "Sledování letu a čekání zdarma",
                                "Urmărirea zborului și timp de așteptare gratuit",
                                "Járatkövetés és ingyenes várakozás",
                                "Suivi du vol et temps d'attente gratuit"),
                        Translations.of("Meet & greet at arrivals",
                                "Empfang am Ankunftsbereich",
                                "Встреча в зоне прилёта",
                                "Accoglienza agli arrivi",
                                "Ontvangst bij aankomst",
                                "Powitanie w hali przylotów",
                                "Зустріч у зоні прильоту",
                                "Recepción en llegadas",
                                "Přivítání v příletové hale",
                                "Întâmpinare la sosiri",
                                "Fogadás az érkezéseknél",
                                "Accueil aux arrivées")));
    }
}
