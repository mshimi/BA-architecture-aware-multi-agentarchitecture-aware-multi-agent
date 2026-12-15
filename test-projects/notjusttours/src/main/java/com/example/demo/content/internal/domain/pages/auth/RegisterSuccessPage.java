package com.example.demo.content.internal.domain.pages.auth;

import com.example.demo.content.internal.domain.pages.Page;
import com.example.demo.content.internal.domain.pages.Section;
import java.util.List;

/**
 * The storefront "check your inbox" page shown right after registering — its {@link #key() key}
 * ({@code "register-success"}, matching the {@code /register/success} route) and default {@link Section}s (the
 * marketing {@link AuthAside}). Served by {@code GET /api/frontend/pages/register-success} until an admin saves an
 * override.
 */
public final class RegisterSuccessPage extends Page {

    public static final String KEY = "register-success";

    @Override
    public String key() {
        return KEY;
    }

    @Override
    public List<Section> sections() {
        return List.of(AuthAside.registerSuccess());
    }
}
