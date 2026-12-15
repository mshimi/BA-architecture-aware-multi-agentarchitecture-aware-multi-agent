package com.example.demo.shared.domain.i18n;

import com.example.demo.language.Language;
import java.util.EnumMap;
import java.util.Map;

/**
 * Builds a {@link Translated} filled for <strong>every</strong> {@link Language} — the helper built-in copy uses so
 * it ships in all storefront languages before an admin has saved anything. The argument order matches the
 * {@link Language} enum.
 *
 * <p>This lives in {@code shared} because three modules now want it. {@code content} had it first, {@code email}
 * duplicated it deliberately — recording in its own Javadoc that "if a third module ever wants it, that is the
 * moment to promote it" — and {@code fulfilment}'s voucher copy is that third module. Both originals are now thin
 * forwarders onto this one, so no existing call site had to move.
 */
public final class Translations {

    private Translations() {
    }

    /**
     * The same value in <strong>every</strong> language. For content that is translatable in principle — so it stays
     * a {@link Translated} an admin can localise later — but whose default reads identically everywhere: proper
     * nouns like a street or a city, a court's name, or a brand. Avoids repeating one literal twelve times.
     */
    public static Translated<String> same(String value) {
        Map<Language, String> values = new EnumMap<>(Language.class);
        for (Language language : Language.values()) {
            values.put(language, value);
        }
        return new Translated<>(values);
    }

    /**
     * English and <strong>only</strong> English — for default copy nobody should machine-translate: the legal clauses
     * of the terms, privacy policy, cookie policy and imprint. Both readers fall back to English for a missing
     * language ({@code Translated#get} and the storefront's {@code translatedFor}), so this renders exactly like
     * {@link #same(String)} would, while telling the truth: the admin editor shows the other eleven languages as
     * <em>empty</em> and prompts for a real translation, instead of marking them done with English text in them.
     *
     * <p>Use {@link #of} for short interface copy (buttons, headings) where a translation is safe to ship, and
     * {@link #same} for values that genuinely read the same everywhere.
     */
    public static Translated<String> englishOnly(String value) {
        return new Translated<>(Map.of(Language.ENGLISH, value));
    }

    public static Translated<String> of(String en, String de, String ru, String it, String nl, String pl, String uk,
            String es, String cs, String ro, String hu, String fr) {
        Map<Language, String> values = new EnumMap<>(Language.class);
        values.put(Language.ENGLISH, en);
        values.put(Language.GERMAN, de);
        values.put(Language.RUSSIAN, ru);
        values.put(Language.ITALIAN, it);
        values.put(Language.DUTCH, nl);
        values.put(Language.POLISH, pl);
        values.put(Language.UKRAINIAN, uk);
        values.put(Language.SPANISH, es);
        values.put(Language.CZECH, cs);
        values.put(Language.ROMANIAN, ro);
        values.put(Language.HUNGARIAN, hu);
        values.put(Language.FRENCH, fr);
        return new Translated<>(values);
    }
}
