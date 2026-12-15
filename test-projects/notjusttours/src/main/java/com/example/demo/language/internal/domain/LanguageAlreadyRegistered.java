package com.example.demo.language.internal.domain;

import com.example.demo.language.Language;

/**
 * The code already has a registered {@link AppLanguage} row.
 *
 * <p>Registration is create-only (F1). The aggregate's {@code @Id} is the enum, so it is never null and Spring Data
 * treats a freshly built aggregate as <em>not new</em> and merges — re-registering an existing code overwrote the
 * live row with the factory defaults, dropping a storefront language from the switcher and emitting only
 * {@code Registered}, so nothing downstream could notice. Change a registered language through the activation,
 * required and sort-order commands instead.
 */
public class LanguageAlreadyRegistered extends IllegalStateException {

    public LanguageAlreadyRegistered(Language code) {
        super("Language " + code.code() + " is already registered");
    }
}
