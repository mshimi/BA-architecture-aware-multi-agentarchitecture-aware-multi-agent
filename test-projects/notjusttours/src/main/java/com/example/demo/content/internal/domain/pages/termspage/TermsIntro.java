package com.example.demo.content.internal.domain.pages.termspage;

import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.content.internal.domain.pages.Translations;
import com.example.demo.shared.domain.i18n.Translated;

/**
 * The terms page <strong>header</strong> — the navy hero above the clauses: {@code eyebrow} / {@code title} /
 * {@code intro} and the revision stamp. Stable {@link #key()} is {@code "termsIntro"}.
 *
 * <p>{@code lastUpdated} is a translatable display string rather than a date: it is editorial (bumped when the
 * wording changes, not when the row is saved) and it is written differently per language — the same reasoning that
 * makes every figure on the company page a {@code Translated}.
 */
public record TermsIntro(String key, boolean visible, Translated<String> eyebrow, Translated<String> title,
        Translated<String> intro, Translated<String> lastUpdated) implements Section {

    /** The stable section key for the terms header. */
    public static final String KEY = "termsIntro";

    /** The built-in default terms header — shown, carrying the copy the storefront shipped with. */
    public static TermsIntro defaults() {
        return new TermsIntro(
                KEY,
                true,
                Translations.of("Legal", "Rechtliches", "Правовая информация", "Note legali", "Juridisch", "Informacje prawne",
                        "Правова інформація", "Aviso legal", "Právní informace", "Informații legale", "Jogi információk",
                        "Mentions légales"),
                Translations.englishOnly("Terms & Conditions"),
                Translations.englishOnly(
                        "The agreement between you and us when you book an excursion or a transfer — what you can expect from us, and what we need from you."),
                Translations.englishOnly("12 August 2026"));
    }
}
