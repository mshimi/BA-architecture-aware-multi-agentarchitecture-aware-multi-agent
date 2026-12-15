package com.example.demo.content.internal.domain.pages.auth;

import com.example.demo.content.internal.domain.pages.Page;
import com.example.demo.content.internal.domain.pages.Section;
import java.util.List;

/**
 * The storefront reset-password page — its {@link #key() key} ({@code "reset-password"}) and default {@link Section}s
 * (the marketing {@link AuthAside}). Served by {@code GET /api/frontend/pages/reset-password} until an admin saves an
 * override.
 */
public final class ResetPasswordPage extends Page {

    public static final String KEY = "reset-password";

    @Override
    public String key() {
        return KEY;
    }

    @Override
    public List<Section> sections() {
        return List.of(AuthAside.resetPassword());
    }
}
