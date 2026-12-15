package com.example.demo.customer;

import com.example.demo.shared.domain.money.Currency;
import com.example.demo.language.Language;
import java.time.Instant;
import java.util.UUID;

/**
 * An authenticated visitor changed their storefront locale preference — published by the storefront when a
 * signed-in user picks a language and/or currency, and consumed by the {@code customer} module to sync the
 * choice onto their {@code CustomerProfile}. An inbound request the customer module owns (like the
 * {@code media} module's {@code DeleteRequested}), so publishers depend only on this public contract.
 *
 * <p>Only the changed dimension is set; the other is {@code null} (a partial update). The {@code userId} is
 * the {@code iam} account id.
 */
public record LocalePreferenceChanged(UUID userId, Language language, Currency currency, Instant occurredAt) {

    public LocalePreferenceChanged(UUID userId, Language language, Currency currency) {
        this(userId, language, currency, Instant.now());
    }
}
