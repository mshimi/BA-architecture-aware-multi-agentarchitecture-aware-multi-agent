package com.example.demo.content.internal.domain.pages.contactpage;

import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.content.internal.domain.pages.Translations;
import com.example.demo.shared.domain.i18n.Translated;

/**
 * The copy <strong>around</strong> the contact form — its heading, the line above it, and the consent sentence
 * underneath. Stable {@link #key()} is {@code "contactForm"}.
 *
 * <p>The form's own field labels and its submit button are not here: they are interface text, and interface text
 * lives in the storefront's translation catalogues with the rest of it. What an admin edits here is the framing —
 * why to write, what to have ready, and what agreeing to send it means.
 */
public record ContactForm(String key, boolean visible, Translated<String> heading, Translated<String> body,
        Translated<String> consent) implements Section {

    /** The stable section key for the contact form copy. */
    public static final String KEY = "contactForm";

    /** The built-in default contact form copy — shown, carrying the copy the storefront shipped with. */
    public static ContactForm defaults() {
        return new ContactForm(
                KEY,
                true,
                Translations.of("Send us a message", "Schreib uns eine Nachricht", "Напишите нам",
                        "Inviaci un messaggio", "Stuur ons een bericht", "Wyślij nam wiadomość",
                        "Напишіть нам повідомлення", "Envíanos un mensaje", "Napište nám zprávu",
                        "Trimite-ne un mesaj", "Küldj nekünk üzenetet", "Envoyez-nous un message"),
                Translations.of(
                        "Have your booking reference handy if your question is about a trip you've already booked — "
                                + "it gets you an answer in one reply instead of three.",
                        "Halte deine Buchungsnummer bereit, wenn es um eine bereits gebuchte Reise geht — so "
                                + "bekommst du die Antwort in einer Nachricht statt in drei.",
                        "Держите номер бронирования под рукой, если вопрос касается уже забронированной поездки, — "
                                + "тогда вы получите ответ с первого раза, а не с третьего.",
                        "Tieni a portata di mano il codice della prenotazione se la domanda riguarda un viaggio "
                                + "già prenotato — così ottieni la risposta in un solo messaggio invece di tre.",
                        "Houd je boekingsnummer bij de hand als je vraag over een al geboekte reis gaat — dan krijg "
                                + "je antwoord in één bericht in plaats van drie.",
                        "Przygotuj numer rezerwacji, jeśli pytanie dotyczy już zarezerwowanej wycieczki — dzięki "
                                + "temu otrzymasz odpowiedź w jednej wiadomości, a nie w trzech.",
                        "Тримайте номер бронювання під рукою, якщо питання стосується вже заброньованої поїздки, — "
                                + "так ви отримаєте відповідь з першого разу, а не з третього.",
                        "Ten a mano tu referencia de reserva si tu pregunta es sobre un viaje ya reservado: así "
                                + "recibirás la respuesta en un solo mensaje en lugar de tres.",
                        "Mějte po ruce číslo rezervace, pokud se dotaz týká již objednané cesty — odpověď tak "
                                + "dostanete v jedné zprávě místo tří.",
                        "Ține la îndemână referința rezervării dacă întrebarea este despre o călătorie deja "
                                + "rezervată — așa primești răspunsul într-un singur mesaj, nu în trei.",
                        "Készítsd elő a foglalási számot, ha a kérdés egy már lefoglalt útról szól — így egy "
                                + "üzenetben kapod meg a választ, nem háromban.",
                        "Gardez votre référence de réservation à portée de main si votre question porte sur un "
                                + "voyage déjà réservé — vous obtiendrez la réponse en un seul message au lieu de "
                                + "trois."),
                // Translated on purpose, even though englishOnly is documented for legal copy. This is a consent
                // notice shown at the point of submitting personal data, and GDPR Art. 12(1) wants that in clear,
                // plain language — which for a German visitor means German, not English. The linked documents are
                // the legal texts; this line is the notice pointing at them, and the link targets are unchanged.
                Translations.of(
                        "By contacting us you agree to our [terms](/terms) and to our handling of your message as "
                                + "described in the [privacy policy](/privacy).",
                        "Mit deiner Nachricht akzeptierst du unsere [AGB](/terms) und die Verarbeitung deiner "
                                + "Nachricht wie in der [Datenschutzerklärung](/privacy) beschrieben.",
                        "Обращаясь к нам, вы принимаете наши [условия](/terms) и согласны с обработкой вашего "
                                + "сообщения, описанной в [политике конфиденциальности](/privacy).",
                        "Contattandoci accetti i nostri [termini](/terms) e il trattamento del tuo messaggio "
                                + "descritto nell'[informativa sulla privacy](/privacy).",
                        "Door contact op te nemen ga je akkoord met onze [voorwaarden](/terms) en met de verwerking "
                                + "van je bericht zoals beschreven in het [privacybeleid](/privacy).",
                        "Kontaktując się z nami, akceptujesz nasz [regulamin](/terms) oraz przetwarzanie Twojej "
                                + "wiadomości opisane w [polityce prywatności](/privacy).",
                        "Звертаючись до нас, ви приймаєте наші [умови](/terms) та обробку вашого повідомлення, "
                                + "описану в [політиці конфіденційності](/privacy).",
                        "Al contactarnos aceptas nuestros [términos](/terms) y el tratamiento de tu mensaje "
                                + "descrito en la [política de privacidad](/privacy).",
                        "Kontaktováním souhlasíte s našimi [podmínkami](/terms) a se zpracováním vaší zprávy "
                                + "popsaným v [zásadách ochrany osobních údajů](/privacy).",
                        "Contactându-ne, accepți [termenii](/terms) noștri și prelucrarea mesajului tău descrisă "
                                + "în [politica de confidențialitate](/privacy).",
                        "A kapcsolatfelvétellel elfogadod az [ÁSZF](/terms)-ünket és az üzeneted kezelését az "
                                + "[adatvédelmi tájékoztató](/privacy) szerint.",
                        "En nous contactant, vous acceptez nos [conditions](/terms) et le traitement de votre "
                                + "message décrit dans la [politique de confidentialité](/privacy)."));
    }
}
