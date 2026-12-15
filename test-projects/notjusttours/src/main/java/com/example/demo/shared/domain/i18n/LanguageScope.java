package com.example.demo.shared.domain.i18n;

import com.example.demo.language.LanguageQueryInput;

/**
 * Which set of languages a <em>dynamic</em> i18n constraint should consider — used by
 * {@link RequiredLanguages} and {@link SupportedLanguages} to query the {@code language} module at
 * validation time, so the rules track the platform's live configuration instead of a hard-coded list.
 */
public enum LanguageScope {

    /** Languages enabled in the public web language switcher. */
    WEB,

    /** Languages enabled for service-side (booking) flows. */
    SERVICE,

    /** Languages flagged required (mandatory content) — a superset of {@link #WEB}. */
    REQUIRED,

    /** Every configured language, regardless of activation. */
    ANY;

    /** The {@link LanguageQueryInput} filter that selects this scope's languages. */
    LanguageQueryInput toFilter() {
        return switch (this) {
            case WEB -> LanguageQueryInput.builder().enabledForWeb(true).build();
            case SERVICE -> LanguageQueryInput.builder().enabledForService(true).build();
            case REQUIRED -> LanguageQueryInput.builder().required(true).build();
            case ANY -> LanguageQueryInput.builder().build();
        };
    }
}
