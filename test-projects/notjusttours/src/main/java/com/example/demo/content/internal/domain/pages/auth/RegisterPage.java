package com.example.demo.content.internal.domain.pages.auth;

import com.example.demo.content.internal.domain.pages.Page;
import com.example.demo.content.internal.domain.pages.Section;
import java.util.List;

/**
 * The storefront register page — its {@link #key() key} ({@code "register"}) and default {@link Section}s (the
 * marketing {@link AuthAside}). Served by {@code GET /api/frontend/pages/register} until an admin saves an override.
 */
public final class RegisterPage extends Page {

    public static final String KEY = "register";

    @Override
    public String key() {
        return KEY;
    }

    @Override
    public List<Section> sections() {
        return List.of(AuthAside.register());
    }
}
