package com.example.demo.language;

import java.time.Instant;

/**
 * Domain events emitted by the {@code AppLanguage} aggregate. Part of the {@code language}
 * module's public API (module root, not {@code internal}) so other modules may react to them via
 * {@code @ApplicationModuleListener}.
 *
 * <p>Sealed: the set of language lifecycle events is closed, so consumers can exhaustively
 * {@code switch} over them.
 */
public sealed interface LanguageEvent {

    /** The language the event concerns. */
    Language language();

    /** When the event occurred. */
    Instant occurredAt();

    /**
     * A new language was registered — inactive everywhere until explicitly activated.
     *
     * @param createdBy audit actor (the registering admin's email or id); may be null when the
     *                  registration carried none
     */
    record Registered(Language language, Instant occurredAt, String createdBy) implements LanguageEvent {
        public Registered(Language language, String createdBy) {
            this(language, Instant.now(), createdBy);
        }
    }

    /** The language became visible in the public web language switcher. */
    record EnabledForWeb(Language language, Instant occurredAt) implements LanguageEvent {
        public EnabledForWeb(Language language) {
            this(language, Instant.now());
        }
    }

    /** The language was hidden from the public web language switcher. */
    record DisabledForWeb(Language language, Instant occurredAt) implements LanguageEvent {
        public DisabledForWeb(Language language) {
            this(language, Instant.now());
        }
    }

    /** The language became available for service-side (booking) flows. */
    record EnabledForService(Language language, Instant occurredAt) implements LanguageEvent {
        public EnabledForService(Language language) {
            this(language, Instant.now());
        }
    }

    /** The language was removed from service-side flows (and consequently from web). */
    record DisabledForService(Language language, Instant occurredAt) implements LanguageEvent {
        public DisabledForService(Language language) {
            this(language, Instant.now());
        }
    }

    /** The language was marked required (also emitted when activating web forces it on). */
    record MarkedRequired(Language language, Instant occurredAt) implements LanguageEvent {
        public MarkedRequired(Language language) {
            this(language, Instant.now());
        }
    }

    /** The language is no longer required — unmarked, or cascaded off when service was disabled. */
    record UnmarkedRequired(Language language, Instant occurredAt) implements LanguageEvent {
        public UnmarkedRequired(Language language) {
            this(language, Instant.now());
        }
    }
}