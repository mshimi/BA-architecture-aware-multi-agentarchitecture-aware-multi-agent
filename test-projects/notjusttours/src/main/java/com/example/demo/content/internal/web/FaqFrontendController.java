package com.example.demo.content.internal.web;

import com.example.demo.content.internal.domain.faq.FaqCategory;
import com.example.demo.content.internal.queries.FaqPageView;
import com.example.demo.content.internal.queries.FaqQueries;
import com.example.demo.content.internal.queries.FaqSearch;
import com.example.demo.content.internal.queries.FaqView;
import com.example.demo.language.Language;
import com.example.demo.shared.web.ApiProblem;
import java.util.List;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Frontend storefront reads of FAQs ({@code /api/frontend/faqs}). Not public: reachable only by the frontend SSR
 * (via the shared frontend key) or an admin — see {@code FrontendApiRules}. Both endpoints return only
 * <strong>active</strong> FAQs, in display order; the frontend caches them and revalidates on a {@code FaqEvent}.
 *
 * <ul>
 *   <li>{@code GET /} — every active FAQ. Feeds a page's FAQ <em>section</em>, which picks which to show by id, so
 *       this stays an unfiltered list the frontend can cache once and reuse.</li>
 *   <li>{@code GET /search} — the FAQ <em>page</em> body: the same FAQs narrowed by category and free text, plus the
 *       category facet the page builds its filter chips from.</li>
 * </ul>
 */
@RestController
@RequestMapping("/api/frontend/faqs")
class FaqFrontendController {

    private final FaqQueries queries;

    FaqFrontendController(FaqQueries queries) {
        this.queries = queries;
    }

    @GetMapping
    List<FaqView> faqs() {
        return queries.activeFaqs();
    }

    /**
     * The FAQ page body. Every parameter is optional and an omitted one means no filter, so a bare
     * {@code GET /search} is the whole active list plus its facet.
     *
     * @param category repeated to filter on several at once ({@code ?category=BOOKING&category=PAYMENT}); any-of
     * @param q        free text matched against the question and answer
     * @param lang     language code (e.g. {@code de}) the text is matched in; omitted matches any language
     */
    @GetMapping("/search")
    FaqPageView search(@RequestParam(required = false) Set<FaqCategory> category,
            @RequestParam(required = false) String q, @RequestParam(required = false) String lang) {
        return queries.search(new FaqSearch(category, q, language(lang)));
    }

    private static Language language(String code) {
        return code == null || code.isBlank() ? null : Language.fromCode(code);
    }

    /**
     * A language code the storefront doesn't ship is the caller's mistake — a bad filter value, not a server fault
     * — so map {@link Language#fromCode}'s rejection to 400 rather than letting it become a bare 500. (An unknown
     * category is caught earlier, by Spring's own enum binding, which already answers 400.)
     */
    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<ProblemDetail> badFilter(IllegalArgumentException ex) {
        return ApiProblem.response(HttpStatus.BAD_REQUEST, "INVALID_FAQ_FILTER", ex.getMessage());
    }
}
