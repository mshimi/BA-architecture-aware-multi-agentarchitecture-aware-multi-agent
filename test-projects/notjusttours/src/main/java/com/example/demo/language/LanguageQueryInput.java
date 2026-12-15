package com.example.demo.language;

import lombok.Builder;

/**
 * Filter for the language query side. Each flag, when set, narrows the result to languages with that
 * activation; leaving a flag {@code null} ignores it. Both {@code null} ⇒ all languages.
 *
 * <p>Built via the generated builder, e.g. {@code LanguageQueryInput.builder().enabledForWeb(true).build()}.
 *
 * @param enabledForService when set, keep only languages whose service activation matches
 * @param enabledForWeb     when set, keep only languages whose web activation matches
 * @param required          when set, keep only languages whose required flag matches
 */
@Builder
public record LanguageQueryInput(Boolean enabledForService, Boolean enabledForWeb, Boolean required) {
}