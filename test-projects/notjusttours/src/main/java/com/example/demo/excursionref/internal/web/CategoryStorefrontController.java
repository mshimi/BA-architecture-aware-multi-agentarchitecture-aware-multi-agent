package com.example.demo.excursionref.internal.web;

import com.example.demo.excursionref.CategoryView;
import com.example.demo.excursionref.ExcursionRefQueries;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The open storefront surface for excursion categories ({@code /api/public/excursion-categories}, no
 * authentication, GET only) — the id + slug + translated name of every <strong>active</strong> category,
 * for the listing page's category filter. Summaries only: nothing internal (sort order, cover, inactive
 * rows) leaks to the public.
 */
@RestController
@RequestMapping("/api/public/excursion-categories")
class CategoryStorefrontController {

    private final ExcursionRefQueries queries;

    CategoryStorefrontController(ExcursionRefQueries queries) {
        this.queries = queries;
    }

    @GetMapping
    List<CategoryView.Summary> activeCategories() {
        return queries.activeCategories();
    }
}
