package com.example.demo.catalog.internal.web.storefront;

import com.example.demo.catalog.internal.queries.LiveExcursionQueries;
import com.example.demo.catalog.internal.queries.views.SitemapExcursion;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Anonymous URL discovery; deliberately has no visitor, accommodation or currency argument. */
@RestController
class SitemapStorefrontController {
    private final LiveExcursionQueries queries;
    private final StorefrontDestinationMapper destinations;

    SitemapStorefrontController(LiveExcursionQueries queries, StorefrontDestinationMapper destinations) {
        this.queries = queries;
        this.destinations = destinations;
    }

    @GetMapping("/api/public/sitemap")
    SitemapView sitemap() {
        return new SitemapView(queries.sitemapExcursions(),
                destinations.destinations(queries.destinationDirectory()).stream()
                        .map(StorefrontDestinationView::slug).distinct().sorted().toList());
    }

    record SitemapView(List<SitemapExcursion> excursions, List<String> destinations) {
    }
}
