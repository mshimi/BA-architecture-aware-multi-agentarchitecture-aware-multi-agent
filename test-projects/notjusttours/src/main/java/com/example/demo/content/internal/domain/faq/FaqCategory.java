package com.example.demo.content.internal.domain.faq;

/**
 * The grouping a {@link Faq} belongs to — a small, closed set of storefront FAQ topics. Persisted by name
 * ({@code @Enumerated(STRING)}).
 */
public enum FaqCategory {
    BOOKING,
    PAYMENT,
    CANCELLATION,
    TRANSFERS,
    EXCURSIONS,
    SUPPORT,
    GENERAL
}
