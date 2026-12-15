package com.example.demo.content.internal.domain.pages.contactpage;

import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.content.internal.domain.pages.Translations;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.List;

/**
 * The three ways to reach a person, as cards over the hero seam. Stable {@link #key()} is {@code "contactChannels"};
 * each card hides independently.
 *
 * <p>A card carries <strong>no address of its own</strong>. {@code kind} says which channel it is — {@code whatsapp},
 * {@code email} or {@code phone} — and the storefront builds the link and the printed number from the company page.
 * Storing an href here would mean a phone number lived in two places, and the one on the contact page would be the
 * one nobody remembered to change. {@code value} overrides the printed line for a channel whose card should read as
 * an invitation ("Chat with us") rather than an address; blank prints the company fact.
 */
public record ContactChannels(String key, boolean visible, List<Channel> channels) implements Section {

    /** The stable section key for the contact channel cards. */
    public static final String KEY = "contactChannels";

    public ContactChannels {
        channels = channels == null ? List.of() : List.copyOf(channels);
    }

    /** One channel card. {@code kind} drives the icon, the accent colour and the link the storefront builds. */
    public record Channel(boolean visible, String kind, Translated<String> label, Translated<String> value,
            Translated<String> detail) {
    }

    /** The built-in default channel cards — shown, the three the storefront shipped with. */
    public static ContactChannels defaults() {
        return new ContactChannels(KEY, true, List.of(
                new Channel(true, "whatsapp",
                        Translations.same("WhatsApp"),
                        Translations.of("Chat with us", "Schreib uns", "Напишите нам", "Scrivici", "Chat met ons",
                                "Napisz do nas", "Напишіть нам", "Escríbenos", "Napište nám", "Scrie-ne",
                                "Írj nekünk", "Écrivez-nous"),
                        Translations.of("Fastest — typically replies in minutes",
                                "Am schnellsten – Antwort meist in Minuten",
                                "Быстрее всего — обычно отвечаем за минуты",
                                "Il più rapido — di solito rispondiamo in pochi minuti",
                                "Het snelst — meestal binnen enkele minuten antwoord",
                                "Najszybciej — zwykle odpowiadamy w kilka minut",
                                "Найшвидше — зазвичай відповідаємо за лічені хвилини",
                                "Lo más rápido — solemos responder en minutos",
                                "Nejrychlejší — obvykle odpovídáme během minut",
                                "Cel mai rapid — de obicei răspundem în câteva minute",
                                "A leggyorsabb — általában percek alatt válaszolunk",
                                "Le plus rapide — réponse en quelques minutes en général")),
                new Channel(true, "email",
                        Translations.of("Email", "E-Mail", "Эл. почта", "Email", "E-mail", "E-mail", "Ел. пошта",
                                "Correo", "E-mail", "E-mail", "E-mail", "E-mail"),
                        Translations.same(""),   // blank on purpose — the value is the company field, injected by the storefront
                        Translations.of("Best for booking changes and documents",
                                "Am besten für Buchungsänderungen und Unterlagen",
                                "Лучше всего для изменений брони и документов",
                                "Ideale per modifiche alla prenotazione e documenti",
                                "Het beste voor boekingswijzigingen en documenten",
                                "Najlepsze do zmian rezerwacji i dokumentów",
                                "Найкраще для змін броні та документів",
                                "Ideal para cambios de reserva y documentos",
                                "Nejlepší pro změny rezervace a dokumenty",
                                "Ideal pentru modificări de rezervare și documente",
                                "A legjobb foglalásmódosításhoz és dokumentumokhoz",
                                "Idéal pour les modifications de réservation et les documents")),
                new Channel(true, "phone",
                        Translations.of("Phone", "Telefon", "Телефон", "Telefono", "Telefoon", "Telefon", "Телефон",
                                "Teléfono", "Telefon", "Telefon", "Telefon", "Téléphone"),
                        Translations.same(""),   // blank on purpose — the value is the company field, injected by the storefront
                        Translations.of("For anything urgent on the day of travel",
                                "Für alles Dringende am Reisetag", "Для срочного в день поездки",
                                "Per qualsiasi urgenza il giorno del viaggio",
                                "Voor alles wat dringend is op de reisdag",
                                "Do pilnych spraw w dniu wyjazdu", "Для термінового в день поїздки",
                                "Para cualquier urgencia el día del viaje",
                                "Pro cokoli naléhavého v den cesty",
                                "Pentru orice urgență în ziua călătoriei",
                                "Bármi sürgős az utazás napján",
                                "Pour toute urgence le jour du voyage"))));
    }
}
