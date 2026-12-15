package com.example.demo.currency;

import lombok.Builder;

/**
 * Filter for the currency query side. Each flag, when set, narrows the result to currencies with that
 * state; leaving a flag {@code null} ignores it. All {@code null} ⇒ all currencies.
 *
 * <p>Built via the generated builder, e.g. {@code CurrencyQueryInput.builder().sales(true).build()}.
 *
 * @param active when set, keep only currencies whose active flag matches
 * @param base   when set, keep only currencies whose base flag matches
 * @param sales  when set, keep only currencies whose sales (client-facing) flag matches
 */
@Builder
public record CurrencyQueryInput(Boolean active, Boolean base, Boolean sales) {
}
