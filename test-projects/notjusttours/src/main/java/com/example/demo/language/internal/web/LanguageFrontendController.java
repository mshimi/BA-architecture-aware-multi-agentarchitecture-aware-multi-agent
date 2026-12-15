package com.example.demo.language.internal.web;

import com.example.demo.language.LanguageQueries;
import com.example.demo.language.LanguageQueryInput;
import com.example.demo.language.LanguageView;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Read API for the languages the storefront offers — the web-enabled ones, ordered by sort order, for the language
 * switcher. Descriptive fields are derived from the {@code Language} enum on the view.
 *
 * <p><strong>Served at two paths, deliberately.</strong>
 *
 * <ul>
 *   <li>{@code /api/frontend/languages} — the original, unchanged. Reachable only by the frontend SSR (via the
 *       shared frontend key) or an admin, per {@code FrontendApiRules}. The Next frontend caches it and revalidates
 *       on a webhook (see the language cache-revalidation listener).</li>
 *   <li>{@code /api/public/languages} — the same answer, open, for clients that cannot hold the shared key. The
 *       mobile app is the reason: Expo inlines {@code EXPO_PUBLIC_*} configuration into the app bundle in plain
 *       text, so shipping the frontend key to a phone would publish it.</li>
 * </ul>
 *
 * <p>One handler rather than two because the response is already a public projection: {@link PublicLanguage} carries
 * display fields only, and the query is filtered to {@code enabledForWeb}. There is nothing here an anonymous caller
 * should not see — which is what makes the second path safe, and why a duplicate class would only be a second thing
 * to keep in step.
 */
@RestController
@RequestMapping({"/api/frontend/languages", "/api/public/languages"})
class LanguageFrontendController {

    private final LanguageQueries queries;

    LanguageFrontendController(LanguageQueries queries) {
        this.queries = queries;
    }

    @GetMapping
    List<PublicLanguage> webLanguages() {
        return queries.getAllLanguages(LanguageQueryInput.builder().enabledForWeb(true).build()).stream()
                .map(LanguageFrontendController::toPublic)
                .toList();
    }

    private static PublicLanguage toPublic(LanguageView language) {
        return new PublicLanguage(language.code().code(), language.nameEnglish(), language.nameNative(),
                language.locale(), language.flagEmoji(), language.direction());
    }

    record PublicLanguage(String code, String nameEnglish, String nameNative, String locale, String flagEmoji,
                          String direction) {
    }
}
