package com.example.demo.content.internal.domain.pages.imprintpage;

import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.content.internal.domain.pages.Translations;
import com.example.demo.shared.domain.i18n.Translated;

/**
 * The imprint <strong>header</strong> — {@code eyebrow} / {@code title} / {@code intro}. Stable {@link #key()} is
 * {@code "imprintIntro"}.
 *
 * <p>No revision stamp, unlike the other three legal headers: an imprint states current facts rather than a version
 * of an agreement, so "last updated" would invite a reader to wonder which version applies to them.
 */
public record ImprintIntro(String key, boolean visible, Translated<String> eyebrow, Translated<String> title,
        Translated<String> intro) implements Section {

    /** The stable section key for the imprint header. */
    public static final String KEY = "imprintIntro";

    /** The built-in default imprint header — shown, carrying the copy the storefront shipped with. */
    public static ImprintIntro defaults() {
        return new ImprintIntro(
                KEY,
                true,
                Translations.of("Legal", "Rechtliches", "Правовая информация", "Note legali", "Juridisch",
                        "Informacje prawne", "Правова інформація", "Aviso legal", "Právní informace",
                        "Informații legale", "Jogi információk", "Mentions légales"),
                Translations.of("Imprint", "Impressum", "Выходные данные", "Note legali", "Colofon", "Nota prawna",
                        "Вихідні дані", "Aviso legal", "Tiráž", "Date legale", "Impresszum", "Mentions légales"),
                Translations.englishOnly(
                        "Information required under § 5 DDG. Who we are, where we are registered, and how to reach us."));
    }
}
