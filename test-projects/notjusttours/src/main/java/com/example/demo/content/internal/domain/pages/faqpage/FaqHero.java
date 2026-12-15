package com.example.demo.content.internal.domain.pages.faqpage;

import com.example.demo.content.internal.domain.pages.Image;
import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.content.internal.domain.pages.Translations;
import com.example.demo.shared.domain.i18n.Translated;

/**
 * The FAQ page <strong>hero</strong> — the navy banner at the top of {@code /faq}. Same shape as the excursions
 * hero: a stable {@link #key()} of {@code "hero"}, a {@code visible} toggle, a reusable {@link Image}
 * {@code background}, and {@code eyebrow} / {@code headline} / {@code subheadline} copy {@link Translated} across
 * every storefront language.
 *
 * <p>This is the page's <strong>only</strong> section. The questions below it are not CMS content — they come from
 * the FAQ store via {@code GET /api/frontend/faqs/search}, filtered by category and free text. An admin curates the
 * questions themselves in the FAQ library, not here; this section is just the copy wrapped around them.
 */
public record FaqHero(String key, boolean visible, Image background, Translated<String> eyebrow,
        Translated<String> headline, Translated<String> subheadline) implements Section {

    /** The stable section key for the FAQ hero. */
    public static final String KEY = "hero";

    /** The built-in default hero — shown, no background image yet, copy in every language. */
    public static FaqHero defaults() {
        return new FaqHero(
                KEY,
                true,
                null, // no background image until an admin picks one (navy gradient until then)
                Translations.of("Help centre",
                        "Hilfebereich",
                        "Центр помощи",
                        "Centro assistenza",
                        "Helpcentrum",
                        "Centrum pomocy",
                        "Центр допомоги",
                        "Centro de ayuda",
                        "Centrum nápovědy",
                        "Centru de ajutor",
                        "Súgóközpont",
                        "Centre d'aide"),
                Translations.of("Questions? We've got answers",
                        "Fragen? Wir haben Antworten",
                        "Есть вопросы? У нас есть ответы",
                        "Domande? Abbiamo le risposte",
                        "Vragen? Wij hebben antwoorden",
                        "Masz pytania? Mamy odpowiedzi",
                        "Питання? У нас є відповіді",
                        "¿Preguntas? Tenemos respuestas",
                        "Máte otázky? Máme odpovědi",
                        "Întrebări? Avem răspunsuri",
                        "Kérdésed van? Nálunk a válasz",
                        "Des questions ? Nous avons les réponses"),
                Translations.of(
                        "Everything about booking, payment, cancellations and transfers — and if you still need us, we're a message away.",
                        "Alles zu Buchung, Zahlung, Stornierung und Transfers — und wenn Sie uns brauchen, sind wir nur eine Nachricht entfernt.",
                        "Всё о бронировании, оплате, отмене и трансферах — а если что-то останется неясным, напишите нам.",
                        "Tutto su prenotazioni, pagamenti, cancellazioni e transfer — e se ti serve altro, siamo a un messaggio di distanza.",
                        "Alles over boeken, betalen, annuleren en transfers — en heb je ons toch nodig, dan zijn we één bericht ver.",
                        "Wszystko o rezerwacji, płatności, anulowaniu i transferach — a jeśli nadal nas potrzebujesz, jesteśmy o jedną wiadomość stąd.",
                        "Усе про бронювання, оплату, скасування та трансфери — а якщо ми все ще потрібні, напишіть нам.",
                        "Todo sobre reservas, pagos, cancelaciones y traslados: y si aún nos necesitas, estamos a un mensaje.",
                        "Vše o rezervaci, platbě, storno podmínkách a transferech — a pokud nás přesto potřebujete, stačí zpráva.",
                        "Totul despre rezervări, plăți, anulări și transferuri — iar dacă tot ai nevoie de noi, suntem la un mesaj distanță.",
                        "Minden a foglalásról, fizetésről, lemondásról és transzferekről — ha pedig mégis kellünk, csak írj nekünk.",
                        "Tout sur la réservation, le paiement, l'annulation et les transferts — et si vous avez encore besoin de nous, un message suffit."));
    }
}
