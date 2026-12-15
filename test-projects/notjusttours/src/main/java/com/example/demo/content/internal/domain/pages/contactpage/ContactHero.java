package com.example.demo.content.internal.domain.pages.contactpage;

import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.content.internal.domain.pages.Translations;
import com.example.demo.shared.domain.i18n.Translated;

/**
 * The contact page <strong>hero</strong> — {@code eyebrow} / {@code heading} / {@code body}. Stable {@link #key()} is
 * {@code "contactHero"}.
 *
 * <p>{@code body} is the same restricted markdown the legal clauses use, so the sentence can name the town the team
 * sits in and the hours they answer without those facts being retyped here: write {@code {city}} and
 * {@code {openingHours}} and the company page fills them in.
 */
public record ContactHero(String key, boolean visible, Translated<String> eyebrow, Translated<String> heading,
        Translated<String> body) implements Section {

    /** The stable section key for the contact hero. */
    public static final String KEY = "contactHero";

    /** The built-in default contact hero — shown, carrying the copy the storefront shipped with. */
    public static ContactHero defaults() {
        return new ContactHero(
                KEY,
                true,
                Translations.of("We're here", "Wir sind da", "Мы на связи", "Siamo qui", "We zijn er",
                        "Jesteśmy tu", "Ми на зв'язку", "Estamos aquí", "Jsme tu", "Suntem aici", "Itt vagyunk",
                        "Nous sommes là"),
                Translations.of("Talk to a real person", "Sprich mit einem echten Menschen",
                        "Поговорите с живым человеком", "Parla con una persona vera", "Praat met een echt mens",
                        "Porozmawiaj z prawdziwą osobą", "Поговоріть із живою людиною",
                        "Habla con una persona real", "Mluvte se skutečným člověkem", "Vorbește cu un om adevărat",
                        "Beszélj egy valódi emberrel", "Parlez à une vraie personne"),
                // Was englishOnly, and said "our team" — two faults in one string. The company is one person, so
                // "we" is the honest voice; and englishOnly is documented for legal clauses nobody should
                // machine-translate, not for body copy. Used here it produced a German page whose heading read
                // "Sprich mit einem echten Menschen" above an English sentence with a German time spliced into it.
                Translations.of(
                        "No bots, no ticket queues you never hear back from. We're in {city}, we know the "
                                + "destinations we sell, and we answer {openingHours}.",
                        "Keine Bots, keine Ticket-Warteschlangen ohne Antwort. Wir sitzen in {city}, wir kennen die "
                                + "Ziele, die wir verkaufen, und wir antworten {openingHours}.",
                        "Никаких ботов и очередей заявок без ответа. Мы находимся в {city}, знаем направления, "
                                + "которые продаём, и отвечаем {openingHours}.",
                        "Nessun bot, nessuna coda di ticket senza risposta. Siamo a {city}, conosciamo le "
                                + "destinazioni che vendiamo e rispondiamo {openingHours}.",
                        "Geen bots, geen ticketwachtrijen zonder antwoord. We zitten in {city}, we kennen de "
                                + "bestemmingen die we verkopen, en we antwoorden {openingHours}.",
                        "Żadnych botów ani zgłoszeń bez odpowiedzi. Jesteśmy w {city}, znamy kierunki, które "
                                + "sprzedajemy, i odpowiadamy {openingHours}.",
                        "Жодних ботів і черг заявок без відповіді. Ми в {city}, знаємо напрямки, які продаємо, "
                                + "і відповідаємо {openingHours}.",
                        "Sin bots ni colas de tickets sin respuesta. Estamos en {city}, conocemos los destinos que "
                                + "vendemos y respondemos {openingHours}.",
                        "Žádní boti, žádné tikety bez odpovědi. Jsme v {city}, známe destinace, které prodáváme, "
                                + "a odpovídáme {openingHours}.",
                        "Fără roboți și fără tichete fără răspuns. Suntem în {city}, cunoaștem destinațiile pe care "
                                + "le vindem și răspundem {openingHours}.",
                        "Semmi bot, semmi válasz nélküli ticket. {city}-ben vagyunk, ismerjük az általunk kínált "
                                + "célpontokat, és {openingHours} válaszolunk.",
                        "Pas de bots, pas de files d'attente sans réponse. Nous sommes à {city}, nous connaissons "
                                + "les destinations que nous vendons, et nous répondons {openingHours}."));
    }
}
