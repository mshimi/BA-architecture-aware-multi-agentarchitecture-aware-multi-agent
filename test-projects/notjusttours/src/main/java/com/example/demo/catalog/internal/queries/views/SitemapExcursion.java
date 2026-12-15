package com.example.demo.catalog.internal.queries.views;

import java.time.Instant;
import java.util.List;

/**
 * Public URL identity only: no prices, visitor state or editorial documents. {@code locales} are the
 * lowercase codes ready for indexing ({@code en} always first — English is implied; other locales appear
 * once editorially approved AND still structurally complete). The frontend decides what to do with them;
 * with enforcement off it ignores the set entirely.
 */
public record SitemapExcursion(String slug, Instant lastModified, List<String> locales) {
}
