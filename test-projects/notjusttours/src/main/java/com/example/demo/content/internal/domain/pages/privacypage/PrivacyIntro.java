package com.example.demo.content.internal.domain.pages.privacypage;

import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.content.internal.domain.pages.Translations;
import com.example.demo.shared.domain.i18n.Translated;

/**
 * The privacy policy <strong>header</strong> — the navy hero above the clauses: {@code eyebrow} / {@code title} /
 * {@code intro} and the revision stamp. Stable {@link #key()} is {@code "privacyIntro"}. See
 * {@code TermsIntro} for why {@code lastUpdated} is translatable rather than a date.
 */
public record PrivacyIntro(String key, boolean visible, Translated<String> eyebrow, Translated<String> title,
        Translated<String> intro, Translated<String> lastUpdated) implements Section {

    /** The stable section key for the privacy header. */
    public static final String KEY = "privacyIntro";

    /** The built-in default privacy header — shown, carrying the copy the storefront shipped with. */
    public static PrivacyIntro defaults() {
        return new PrivacyIntro(
                KEY,
                true,
                Translations.of("Legal", "Rechtliches", "Правовая информация", "Note legali", "Juridisch",
                        "Informacje prawne", "Правова інформація", "Aviso legal", "Právní informace",
                        "Informații legale", "Jogi információk", "Mentions légales"),
                Translations.of("Privacy Policy",
                        "Datenschutzerklärung",
                        "Политика конфиденциальности",
                        "Informativa sulla privacy",
                        "Privacyverklaring",
                        "Polityka prywatności",
                        "Політика конфіденційності",
                        "Política de privacidad",
                        "Zásady ochrany osobních údajů",
                        "Politica de confidențialitate",
                        "Adatvédelmi tájékoztató",
                        "Politique de confidentialité"),
                Translations.of(
                        "What we collect when you book, why we need it, who sees it, and how to get it back or have it deleted. In plain language.",
                        "Was wir bei einer Buchung erheben, warum wir es brauchen, wer es sieht und wie Sie es zurückbekommen oder löschen lassen. In klarer Sprache.",
                        "Что мы собираем при бронировании, зачем это нужно, кто это видит и как получить данные обратно или удалить их. Простыми словами.",
                        "Cosa raccogliamo quando prenoti, perché ci serve, chi lo vede e come riaverlo o farlo cancellare. In parole semplici.",
                        "Wat wij verzamelen als je boekt, waarom wij het nodig hebben, wie het ziet en hoe je het terugkrijgt of laat wissen. In gewone taal.",
                        "Co zbieramy przy rezerwacji, po co nam to, kto to widzi i jak odzyskać dane albo je usunąć. Prostym językiem.",
                        "Що ми збираємо під час бронювання, навіщо це потрібно, хто це бачить і як отримати дані назад або видалити їх. Простими словами.",
                        "Qué recogemos cuando reservas, por qué lo necesitamos, quién lo ve y cómo recuperarlo o hacer que se borre. En lenguaje claro.",
                        "Co shromažďujeme při rezervaci, proč to potřebujeme, kdo to vidí a jak to získat zpět nebo nechat smazat. Srozumitelně.",
                        "Ce colectăm când rezervi, de ce ne trebuie, cine vede și cum să le primești înapoi sau să le ștergi. Pe înțelesul tuturor.",
                        "Mit gyűjtünk foglaláskor, miért kell, ki látja, és hogyan kaphatod vissza vagy töröltetheted. Közérthetően.",
                        "Ce que nous collectons quand vous réservez, pourquoi, qui le voit, et comment le récupérer ou le faire effacer. En clair."),
                // Bumped with the 2026-08-13 rewrite. The terms carry the same stamp; a reader uses this date to
                // tell versions apart, so a stale one on a materially rewritten document is worse than no date.
                Translations.englishOnly("13 August 2026"));
    }
}
