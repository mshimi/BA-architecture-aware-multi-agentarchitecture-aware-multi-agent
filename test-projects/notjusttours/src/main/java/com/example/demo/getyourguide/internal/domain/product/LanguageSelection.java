package com.example.demo.getyourguide.internal.domain.product;

/** A fixed guide-language code; an absent selection on the option inherits the source offering. */
public record LanguageSelection(
        String languageCode) {
}

