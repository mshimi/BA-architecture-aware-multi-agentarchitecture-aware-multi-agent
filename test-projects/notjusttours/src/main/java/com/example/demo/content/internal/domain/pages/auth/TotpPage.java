package com.example.demo.content.internal.domain.pages.auth;

import com.example.demo.content.internal.domain.pages.Page;
import com.example.demo.content.internal.domain.pages.Section;
import java.util.List;

/**
 * The storefront two-factor challenge page — its {@link #key() key} ({@code "login-totp"}, matching the
 * {@code /login/totp} route) and default {@link Section}s (the marketing {@link AuthAside}). Served by
 * {@code GET /api/frontend/pages/login-totp} until an admin saves an override.
 */
public final class TotpPage extends Page {

    public static final String KEY = "login-totp";

    @Override
    public String key() {
        return KEY;
    }

    @Override
    public List<Section> sections() {
        return List.of(AuthAside.totp());
    }
}
