package com.example.demo.content.internal.domain.pages.auth;

import com.example.demo.content.internal.domain.pages.Page;
import com.example.demo.content.internal.domain.pages.Section;
import java.util.List;

/**
 * The storefront login page — its {@link #key() key} ({@code "login"}) and default {@link Section}s (the marketing
 * {@link AuthAside}). Served by {@code GET /api/frontend/pages/login} until an admin saves an override.
 */
public final class LoginPage extends Page {

    public static final String KEY = "login";

    @Override
    public String key() {
        return KEY;
    }

    @Override
    public List<Section> sections() {
        return List.of(AuthAside.login());
    }
}
