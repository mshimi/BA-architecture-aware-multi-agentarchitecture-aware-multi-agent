package com.example.demo.content.internal.web;

import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.content.internal.queries.PageContentQueries;
import java.util.List;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Storefront read of page content. Every response is the page's ordered <strong>visible</strong> sections (the saved
 * override, or the built-in defaults when nothing is saved).
 *
 * <ul>
 *   <li>{@code GET /} — <strong>all</strong> registered pages keyed by page key, in one call the frontend caches
 *       forever and revalidates on a {@code ContentEvent}.</li>
 *   <li>{@code GET /{key}} — a single page's sections, or <strong>204</strong> when it has neither a save nor a
 *       default.</li>
 * </ul>
 *
 * <p><strong>Served at two paths, deliberately.</strong>
 *
 * <ul>
 *   <li>{@code /api/frontend/pages} — the original, unchanged. Reachable only by the frontend SSR (via the shared
 *       frontend key) or an admin, per {@code FrontendApiRules}.</li>
 *   <li>{@code /api/public/pages} — the same answer, open, for clients that cannot hold the shared key. The mobile
 *       app is the reason: Expo inlines {@code EXPO_PUBLIC_*} configuration into the app bundle in plain text, so
 *       shipping the frontend key to a phone would publish it.</li>
 * </ul>
 *
 * <p>One handler rather than two because this is already published copy: the <em>visible</em> sections of the
 * storefront's own pages — the same words any visitor reads on the website. A section an admin has hidden never
 * leaves the query, so nothing is exposed to an anonymous caller that the website does not already show.
 */
@RestController
@RequestMapping({"/api/frontend/pages", "/api/public/pages"})
class PageContentFrontendController {

    private final PageContentQueries queries;

    PageContentFrontendController(PageContentQueries queries) {
        this.queries = queries;
    }

    @GetMapping
    Map<String, List<Section>> pages() {
        return queries.allPages();
    }

    /**
     * Ready-for-indexing locale codes per page key (SEO batch 3) — {@code en} implied and always present. Pages
     * without a saved readiness row are absent; the frontend reads absence as "English only" once its enforcement
     * flag is on, and ignores this map entirely while it is off. Same caching story as the sections above.
     */
    @GetMapping("/readiness")
    Map<String, List<String>> readiness() {
        return queries.localeReadiness();
    }

    @GetMapping("/{key}")
    ResponseEntity<List<Section>> page(@PathVariable String key) {
        return queries.sections(key).map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.noContent().build());
    }
}
