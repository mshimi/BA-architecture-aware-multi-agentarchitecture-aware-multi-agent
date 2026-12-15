package com.example.demo.content.internal.domain.pages.homepage;

import com.example.demo.content.internal.domain.faq.FaqDefaults;
import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.content.internal.domain.pages.Translations;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.List;
import java.util.UUID;

/**
 * The home page <strong>FAQ</strong> section — an editable section header ({@code eyebrow} / {@code heading} /
 * {@code subheading}) plus a curated selection of {@code faqIds}: references (by id, in display order) to the
 * standalone {@code Faq} entities to show, at most {@link #MAX_QUESTIONS}. The questions / answers themselves live in
 * the {@code faqs} table (reused, translatable) — this section only picks which ones appear. Its stable {@link #key()}
 * is {@code "faq"}. {@link #defaults()} shows the built-in FAQs (see {@link FaqDefaults}).
 *
 * <p>The three label fields cover the block's call to action, which was hard-coded in the storefront component while
 * everything around it was editable — the WhatsApp button, the reassurance under it and the link out to the help
 * centre. The WhatsApp <em>address</em> is not here: that comes from the company page, like every other contact
 * detail.
 */
public record FaqSection(String key, boolean visible, Translated<String> eyebrow, Translated<String> heading,
        Translated<String> subheading, Translated<String> whatsappCtaLabel, Translated<String> whatsappNote,
        Translated<String> seeAllLabel, List<UUID> faqIds) implements Section {

    /** The stable section key for the FAQ block. */
    public static final String KEY = "faq";

    /** The most FAQ questions a page may pin to this section. */
    public static final int MAX_QUESTIONS = 10;

    public FaqSection {
        faqIds = faqIds == null ? List.of() : List.copyOf(faqIds);
        if (faqIds.size() > MAX_QUESTIONS) {
            throw new IllegalArgumentException(
                    "A FAQ section references at most " + MAX_QUESTIONS + " questions, got " + faqIds.size());
        }
    }

    /** The built-in default FAQ section — shown, header in every language, all six seeded questions pinned. */
    public static FaqSection defaults() {
        return new FaqSection(
                KEY,
                true,
                Translations.of("FAQ", "FAQ", "FAQ", "FAQ", "FAQ", "FAQ", "FAQ", "FAQ", "FAQ", "FAQ", "FAQ", "FAQ"),
                Translations.of("Questions? We've got answers",
                        "Fragen? Wir haben die Antworten",
                        "Вопросы? У нас есть ответы",
                        "Domande? Abbiamo le risposte",
                        "Vragen? Wij hebben de antwoorden",
                        "Pytania? Mamy odpowiedzi",
                        "Питання? У нас є відповіді",
                        "¿Preguntas? Tenemos las respuestas",
                        "Otázky? Máme odpovědi",
                        "Întrebări? Avem răspunsurile",
                        "Kérdések? Nálunk a válaszok",
                        "Des questions ? Nous avons les réponses"),
                Translations.of("Everything you need to know before you book. Still stuck? We're a message away.",
                        "Alles, was Sie vor der Buchung wissen müssen. Noch Fragen? Wir sind nur eine Nachricht entfernt.",
                        "Всё, что нужно знать перед бронированием. Остались вопросы? Напишите нам.",
                        "Tutto ciò che devi sapere prima di prenotare. Hai ancora dubbi? Siamo a un messaggio di distanza.",
                        "Alles wat je moet weten voordat je boekt. Toch nog vragen? Wij staan voor je klaar.",
                        "Wszystko, co musisz wiedzieć przed rezerwacją. Masz wątpliwości? Napisz do nas.",
                        "Усе, що потрібно знати перед бронюванням. Залишились питання? Напишіть нам.",
                        "Todo lo que necesitas saber antes de reservar. ¿Aún tienes dudas? Escríbenos.",
                        "Vše, co potřebujete vědět před rezervací. Stále máte otázky? Napište nám.",
                        "Tot ce trebuie să știi înainte de a rezerva. Ai încă întrebări? Suntem la un mesaj distanță.",
                        "Minden, amit tudnod kell foglalás előtt. Maradt kérdésed? Csak egy üzenetre vagyunk.",
                        "Tout ce que vous devez savoir avant de réserver. Encore une question ? Écrivez-nous."),
                Translations.of("Chat with us on WhatsApp", "Schreib uns auf WhatsApp", "Напишите нам в WhatsApp",
                        "Scrivici su WhatsApp", "Chat met ons op WhatsApp", "Napisz do nas na WhatsApp",
                        "Напишіть нам у WhatsApp", "Chatea con nosotros por WhatsApp", "Napište nám na WhatsApp",
                        "Scrie-ne pe WhatsApp", "Írj nekünk WhatsAppon", "Discutez avec nous sur WhatsApp"),
                Translations.of("Typically replies within minutes", "Antwort meist innerhalb von Minuten",
                        "Обычно отвечаем за минуты", "Di solito rispondiamo in pochi minuti",
                        "Meestal binnen enkele minuten antwoord", "Zwykle odpowiadamy w kilka minut",
                        "Зазвичай відповідаємо за лічені хвилини", "Solemos responder en minutos",
                        "Obvykle odpovídáme během minut", "De obicei răspundem în câteva minute",
                        "Általában percek alatt válaszolunk", "Réponse en quelques minutes en général"),
                Translations.of("See all FAQs", "Alle FAQs ansehen", "Все вопросы", "Vedi tutte le FAQ",
                        "Bekijk alle FAQ's", "Zobacz wszystkie pytania", "Усі запитання", "Ver todas las preguntas",
                        "Zobrazit všechny dotazy", "Vezi toate întrebările", "Összes kérdés",
                        "Voir toutes les questions"),
                FaqDefaults.homepageQuestionIds());
    }
}
