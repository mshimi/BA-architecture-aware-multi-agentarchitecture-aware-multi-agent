package com.example.demo.language;

/**
 * Supported UI / service languages, identified by ISO 639-1 code.
 *
 * <p>Ported from the Go {@code internationalisation} domain: each language carries its
 * English name, native name, BCP&nbsp;47 locale tag, flag emoji (for the language switcher),
 * and text direction.
 *
 * <p>Part of the {@code language} module's public API (lives in the module root,
 * not under {@code internal}), so other modules may reference languages directly.
 */
public enum Language {

    ENGLISH("en", "English", "English", "en-US", "🇺🇸", false),
    GERMAN("de", "German", "Deutsch", "de-DE", "🇩🇪", false),
    RUSSIAN("ru", "Russian", "Русский", "ru-RU", "🇷🇺", false),
    ITALIAN("it", "Italian", "Italiano", "it-IT", "🇮🇹", false),
    DUTCH("nl", "Dutch", "Nederlands", "nl-NL", "🇳🇱", false),
    POLISH("pl", "Polish", "Polski", "pl-PL", "🇵🇱", false),
    UKRAINIAN("uk", "Ukrainian", "Українська", "uk-UA", "🇺🇦", false),
    SPANISH("es", "Spanish", "Español", "es-ES", "🇪🇸", false),
    CZECH("cs", "Czech", "Čeština", "cs-CZ", "🇨🇿", false),
    ROMANIAN("ro", "Romanian", "Română", "ro-RO", "🇷🇴", false),
    HUNGARIAN("hu", "Hungarian", "Magyar", "hu-HU", "🇭🇺", false),
    FRENCH("fr", "French", "Français", "fr-FR", "🇫🇷", false);

    private final String code;
    private final String nameEnglish;
    private final String nameNative;
    private final String locale;
    private final String flagEmoji;
    private final boolean rightToLeft;

    Language(String code, String nameEnglish, String nameNative, String locale, String flagEmoji, boolean rightToLeft) {
        this.code = code;
        this.nameEnglish = nameEnglish;
        this.nameNative = nameNative;
        this.locale = locale;
        this.flagEmoji = flagEmoji;
        this.rightToLeft = rightToLeft;
    }

    /** ISO 639-1 language code, e.g. {@code "en"}. */
    public String code() {
        return code;
    }

    /** English name of the language, e.g. {@code "German"}. */
    public String nameEnglish() {
        return nameEnglish;
    }

    /** Native name of the language, e.g. {@code "Deutsch"}. */
    public String nameNative() {
        return nameNative;
    }

    /** BCP 47 locale tag, e.g. {@code "de-DE"}. */
    public String locale() {
        return locale;
    }

    /** Flag emoji shown in the language switcher, e.g. {@code "🇩🇪"}. */
    public String flagEmoji() {
        return flagEmoji;
    }

    /** Whether the script is written right-to-left (RTL). */
    public boolean isRightToLeft() {
        return rightToLeft;
    }

    /** Text direction, {@code "rtl"} or {@code "ltr"} — convenient for the {@code dir} HTML attribute. */
    public String direction() {
        return rightToLeft ? "rtl" : "ltr";
    }

    /**
     * Resolves a {@link Language} from its ISO code (case-insensitive).
     *
     * @throws IllegalArgumentException if no language matches the given code
     */
    public static Language fromCode(String code) {
        for (Language language : values()) {
            if (language.code.equalsIgnoreCase(code)) {
                return language;
            }
        }
        throw new IllegalArgumentException("Unsupported language code: " + code);
    }
}