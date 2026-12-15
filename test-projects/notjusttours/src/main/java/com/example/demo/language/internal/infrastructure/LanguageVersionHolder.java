package com.example.demo.language.internal.infrastructure;

import com.example.demo.language.LanguageEvent;
import com.example.demo.language.LanguageQueries;
import com.example.demo.language.LanguageQueryInput;
import com.example.demo.language.LanguageView;
import com.example.demo.shared.infrastructure.CanonicalDigest;
import com.example.demo.shared.web.ResourceVersionSource;
import java.util.Arrays;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * The current version of the storefront language list — reported as {@code X-Language-Version} on every API response
 * so a client can cache the switcher's contents and refetch only when they actually change.
 *
 * <p>Mirrors the content module's version holder; see {@link ResourceVersionSource} for why the value is a
 * fingerprint of the served payload rather than a timestamp.
 */
@Component
class LanguageVersionHolder implements ResourceVersionSource {

    static final String HEADER = "X-Language-Version";

    private static final Logger log = LoggerFactory.getLogger(LanguageVersionHolder.class);

    private final LanguageQueries queries;
    private final Object lock = new Object();

    private volatile String version;

    LanguageVersionHolder(LanguageQueries queries) {
        this.queries = queries;
    }

    @Override
    public String headerName() {
        return HEADER;
    }

    @Override
    public String version() {
        return version;
    }

    @EventListener(ApplicationReadyEvent.class)
    void onReady() {
        recompute();
    }

    /** Register, web/service activation, required toggle, reorder — the same net {@code LanguageCacheRevalidationListener} casts. */
    @ApplicationModuleListener
    void on(LanguageEvent event) {
        recompute();
    }

    private void recompute() {
        synchronized (lock) {
            try {
                String recomputed = CanonicalDigest.of(payload());
                if (!recomputed.equals(version)) {
                    log.info("Language version {} -> {}", version, recomputed);
                    version = recomputed;
                }
            } catch (RuntimeException e) {
                log.error("Could not recompute the language version; keeping {}", version, e);
            }
        }
    }

    /**
     * Exactly the fields {@code LanguageFrontendController.PublicLanguage} serves, in its order, taken from the same
     * query with the same filter — so this version moves when the response moves, and not otherwise. Adding a field
     * there means adding it here.
     *
     * <p>Field values as a plain list rather than a record: the digest needs the values, not their names, and a list
     * cannot drift out of step with a projection through a rename. The query's own ordering is kept (the list is
     * served in sort order), so a reorder is a change — which it is, to the switcher.
     */
    private List<List<String>> payload() {
        return queries.getAllLanguages(LanguageQueryInput.builder().enabledForWeb(true).build()).stream()
                .map(LanguageVersionHolder::fields)
                .toList();
    }

    private static List<String> fields(LanguageView language) {
        return Arrays.asList(language.code().code(), language.nameEnglish(), language.nameNative(),
                language.locale(), language.flagEmoji(), language.direction());
    }
}
