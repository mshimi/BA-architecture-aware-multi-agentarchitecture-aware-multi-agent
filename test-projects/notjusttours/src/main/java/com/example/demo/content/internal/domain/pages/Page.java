package com.example.demo.content.internal.domain.pages;

import java.util.List;

/**
 * Base for a storefront page — a reusable definition of a page's {@link #key() key} and its default, ordered
 * {@link Section}s (the order is the layout order). Concrete pages (e.g. {@code Homepage}) supply both. The defaults
 * are what {@code GET /api/frontend/pages/{key}} serves until an admin saves an override.
 */
public abstract class Page {

    /** The key this page is stored / served under (e.g. {@code "home"}). */
    public abstract String key();

    /** The page's built-in default sections, in layout order. */
    public abstract List<Section> sections();
}
