package com.example.demo.language;

/**
 * Read models for a supported language. Purpose-built for the query (read) side of CQRS, decoupled
 * from the {@code AppLanguage} JPA aggregate so reads never depend on the write model.
 *
 * <p>Only {@code code} and the activation/ordering state are persisted; the descriptive attributes
 * (English/native name, locale, flag emoji, direction) live on the {@link Language} enum, so they
 * are <em>derived</em> from {@code code} rather than carried as fields. This keeps the view
 * constructable straight from a JPQL projection over the real columns
 * ({@code code, enabledForWeb, enabledForService, sortOrder}).
 *
 * {@link Detail} for the full admin view.
 */
public sealed interface LanguageView {

    /** The language identity. */
    Language code();

    /** Native name, e.g. {@code "Deutsch"} — derived from {@link #code()}. */
    default String nameNative() {
        return code().nameNative();
    }

    /** Flag emoji for the switcher — derived from {@link #code()}. */
    default String flagEmoji() {
        return code().flagEmoji();
    }

    /** Text direction, {@code "ltr"} or {@code "rtl"} — derived from {@link #code()}. */
    default String direction() {
        return code().direction();
    }

    /** English name, e.g. {@code "German"} — derived from {@link #code()}. */
    default String nameEnglish() {
        return code().nameEnglish();
    }

    /** BCP 47 locale tag, e.g. {@code "de-DE"} — derived from {@link #code()}. */
    default String locale() {
        return code().locale();
    }

    /** Whether the language renders right-to-left — derived from {@link #code()}. */
    default boolean isRightToLeft() {
        return code().isRightToLeft();
    }

    /**
     * Full projection for the admin language management view. Carries the {@code code} plus the
     * persisted activation/ordering state; descriptive attributes are derived from the enum.
     *
     * @param code              the language identity
     * @param enabledForWeb     visible in the public language switcher
     * @param enabledForService available for service-side (booking) flows
     * @param required          mandatory content (always true while enabled for web)
     * @param sortOrder         ordering within the switcher
     */
    record Detail(
            Language code,
            boolean enabledForWeb,
            boolean enabledForService,
            boolean required,
            int sortOrder) implements LanguageView {
    }
}