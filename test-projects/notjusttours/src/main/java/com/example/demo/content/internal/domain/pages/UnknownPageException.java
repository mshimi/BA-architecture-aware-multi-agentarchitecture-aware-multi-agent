package com.example.demo.content.internal.domain.pages;

/**
 * Thrown when a page key does not name a registered {@link Page} — an unknown page cannot be saved, so a typo or a
 * stray key can never create a junk content row. Mapped to {@code 404 Not Found} at the web edge.
 */
public class UnknownPageException extends RuntimeException {

    public UnknownPageException(String pageKey) {
        super("No page is registered under key '" + pageKey + "'");
    }
}
