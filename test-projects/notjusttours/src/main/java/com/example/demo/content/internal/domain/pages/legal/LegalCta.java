package com.example.demo.content.internal.domain.pages.legal;

import com.example.demo.content.internal.domain.pages.Link;
import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.content.internal.domain.pages.Translations;
import com.example.demo.shared.domain.i18n.Translated;

/**
 * The closing card every long-form legal page ends on — the one place a document stops explaining and points at a
 * person. One section type reused across {@code terms}, {@code privacy} and {@code cookies} rather than three
 * identical records, the same way a single {@code authAside} serves all seven auth pages; each page holds its own
 * instance, so an admin can word it differently per document or hide it on one.
 *
 * <p>Stable {@link #key()} is {@code "legalCta"}. Short interface copy, so {@link #defaults()} ships real
 * translations — unlike the clauses themselves, which stay English until a lawyer translates them.
 */
public record LegalCta(String key, boolean visible, Translated<String> heading, Translated<String> body,
        Link primaryCta, Link secondaryCta) implements Section {

    /** The stable section key for the closing legal CTA. */
    public static final String KEY = "legalCta";

    /** The built-in default closing CTA — shown, copy in every language. */
    public static LegalCta defaults() {
        return new LegalCta(
                KEY,
                true,
                Translations.of("Still have questions?", "Noch Fragen?", "Остались вопросы?", "Hai ancora domande?",
                        "Nog vragen?", "Masz jeszcze pytania?", "Залишилися питання?", "¿Todavía tienes dudas?",
                        "Máte ještě otázky?", "Mai ai întrebări?", "Van még kérdésed?", "Encore des questions ?"),
                Translations.of(
                        "Our team answers in minutes, every day of the week. Check the help centre for the quick answers, or message us and a real person will pick it up.",
                        "Unser Team antwortet in Minuten, jeden Tag der Woche. Im Hilfe-Center findest du die schnellen Antworten – oder schreib uns, und ein echter Mensch übernimmt.",
                        "Наша команда отвечает за считаные минуты, каждый день недели. Быстрые ответы — в справочном центре, или напишите нам, и ответит живой человек.",
                        "Il nostro team risponde in pochi minuti, tutti i giorni. Nel centro assistenza trovi le risposte rapide, oppure scrivici e ti risponderà una persona vera.",
                        "Ons team antwoordt binnen enkele minuten, elke dag van de week. Kijk in het helpcentrum voor snelle antwoorden, of stuur ons een bericht — een echt mens pakt het op.",
                        "Nasz zespół odpowiada w kilka minut, codziennie. Szybkie odpowiedzi znajdziesz w centrum pomocy, albo napisz do nas — odpisze prawdziwa osoba.",
                        "Наша команда відповідає за лічені хвилини, щодня. Швидкі відповіді — у довідковому центрі, або напишіть нам, і відповість жива людина.",
                        "Nuestro equipo responde en minutos, todos los días. Consulta el centro de ayuda para las respuestas rápidas, o escríbenos y te contestará una persona real.",
                        "Náš tým odpovídá během minut, každý den v týdnu. Rychlé odpovědi najdete v centru nápovědy, nebo nám napište a ozve se skutečný člověk.",
                        "Echipa noastră răspunde în câteva minute, în fiecare zi. Găsești răspunsurile rapide în centrul de ajutor, sau scrie-ne și îți va răspunde un om adevărat.",
                        "Csapatunk percek alatt válaszol, a hét minden napján. A gyors válaszokat megtalálod a súgóközpontban, vagy írj nekünk — egy valódi ember veszi fel a fonalat.",
                        "Notre équipe répond en quelques minutes, tous les jours. Consultez le centre d'aide pour les réponses rapides, ou écrivez-nous : une vraie personne prendra le relais."),
                new Link(Translations.of("Contact us", "Kontakt", "Связаться с нами", "Contattaci", "Neem contact op",
                        "Skontaktuj się", "Зв'язатися з нами", "Contáctanos", "Kontaktujte nás", "Contactează-ne",
                        "Kapcsolat", "Nous contacter"), "/contact", false),
                new Link(Translations.of("Visit the help centre", "Zum Hilfe-Center", "Справочный центр",
                        "Vai al centro assistenza", "Naar het helpcentrum", "Przejdź do centrum pomocy",
                        "Довідковий центр", "Ir al centro de ayuda", "Do centra nápovědy",
                        "Vezi centrul de ajutor", "Súgóközpont", "Voir le centre d'aide"), "/faq", false));
    }
}
