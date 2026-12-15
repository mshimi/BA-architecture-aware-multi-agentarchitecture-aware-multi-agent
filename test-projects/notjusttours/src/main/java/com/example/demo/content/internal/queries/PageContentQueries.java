package com.example.demo.content.internal.queries;

import com.example.demo.content.internal.domain.PageContent;
import com.example.demo.content.internal.domain.PageContentRepository;
import com.example.demo.content.internal.domain.pages.PageDefaults;
import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.shared.annotations.Queries;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.transaction.annotation.Transactional;

/** Reads for page content — the sections (public storefront, falling back to built-in defaults) and the admin view. */
@Queries
public class PageContentQueries {

    private final PageContentRepository pages;
    private final com.example.demo.content.internal.domain.PageLocaleReadinessRepository readiness;

    PageContentQueries(PageContentRepository pages,
            com.example.demo.content.internal.domain.PageLocaleReadinessRepository readiness) {
        this.pages = pages;
        this.readiness = readiness;
    }

    /**
     * Every page's ready-for-indexing locale codes (SEO batch 3), keyed by page key — implied {@code en} first,
     * the rest sorted. Only pages with a saved readiness row appear; once enforcement is on, an absent key reads
     * as "English only" on the frontend. Cached forever there and busted by {@code PageReadinessChanged}.
     */
    @Transactional(readOnly = true)
    public Map<String, List<String>> localeReadiness() {
        return readiness.all().stream().collect(Collectors.toMap(
                com.example.demo.content.internal.domain.PageLocaleReadiness::pageKey,
                row -> readyCodes(row.readyLocales()),
                (a, b) -> a,
                LinkedHashMap::new));
    }

    /** One page's ready codes — {@code ["en"]} when it has no saved row (English is always implied). */
    @Transactional(readOnly = true)
    public List<String> localeReadiness(String pageKey) {
        return readyCodes(readiness.findByKey(pageKey)
                .map(com.example.demo.content.internal.domain.PageLocaleReadiness::readyLocales)
                .orElseGet(Set::of));
    }

    private static List<String> readyCodes(Set<com.example.demo.language.Language> ready) {
        return java.util.stream.Stream.concat(
                        java.util.stream.Stream.of(com.example.demo.language.Language.ENGLISH),
                        ready.stream())
                .map(com.example.demo.language.Language::code)
                .distinct()
                .sorted(java.util.Comparator.comparing((String code) -> !code.equals("en")).thenComparing(c -> c))
                .toList();
    }

    /**
     * The <strong>public</strong> (storefront) view of a page's sections: the saved override if it has one, otherwise
     * the page's built-in {@link PageDefaults defaults} (e.g. the home page), otherwise empty when the page has
     * neither. Only <strong>visible</strong> sections are returned — hidden ({@code visible == false}) sections are
     * admin-facing and never leak to the storefront.
     */
    @Transactional(readOnly = true)
    public Optional<List<Section>> sections(String pageKey) {
        return pages.findByKey(pageKey)
                .map(page -> withMissingDefaults(pageKey, page.sections()))
                .or(() -> PageDefaults.forKey(pageKey))
                .map(sections -> sections.stream().filter(Section::visible).toList());
    }

    /**
     * A saved page, completed with any default section it does not know yet. A save snapshots the sections that
     * existed <em>when it was made</em> — so a section type added to a page's defaults afterwards would never
     * surface on any page that was ever saved, in the storefront or the editor. Absence from a save can only mean
     * "didn't exist yet", never "the admin removed it": hiding stores the section with {@code visible == false},
     * and the editor has no delete. Missing defaults are appended in their declared order, carrying their shipped
     * visibility, so a new section behaves on a saved page exactly as it does on a never-saved one.
     */
    private static List<Section> withMissingDefaults(String pageKey, List<Section> saved) {
        List<Section> defaults = PageDefaults.forKey(pageKey).orElseGet(List::of);
        Set<String> savedKeys = saved.stream().map(Section::key).collect(Collectors.toUnmodifiableSet());
        List<Section> missing = defaults.stream().filter(section -> !savedKeys.contains(section.key())).toList();
        if (missing.isEmpty()) {
            return saved;
        }
        List<Section> completed = new ArrayList<>(saved);
        completed.addAll(missing);
        return List.copyOf(completed);
    }

    /**
     * The <strong>public</strong> (storefront) view of <em>every</em> registered page keyed by page key — each page's
     * effective visible sections (saved override or built-in defaults). One call the frontend can cache forever and
     * revalidate on a {@code ContentEvent}, instead of one request per page.
     */
    @Transactional(readOnly = true)
    public Map<String, List<Section>> allPages() {
        Map<String, List<Section>> byKey = new LinkedHashMap<>();
        for (String pageKey : PageDefaults.registeredKeys()) {
            sections(pageKey).ifPresent(sections -> byKey.put(pageKey, sections));
        }
        return byKey;
    }

    /**
     * The admin editor view of a page — every section (including hidden ones), the saved override if there is one,
     * otherwise the page's built-in {@link PageDefaults defaults} so the admin can start editing a page that has never
     * been saved ({@code updatedAt} is null then).
     */
    @Transactional(readOnly = true)
    public Optional<PageContentView> page(String pageKey) {
        return pages.findByKey(pageKey)
                .map(page -> new PageContentView(page.pageKey(),
                        withMissingDefaults(pageKey, page.sections()), page.updatedAt()))
                .or(() -> PageDefaults.forKey(pageKey).map(sections -> new PageContentView(pageKey, sections, null)));
    }
}
