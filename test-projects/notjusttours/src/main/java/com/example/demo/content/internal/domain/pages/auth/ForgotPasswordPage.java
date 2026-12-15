package com.example.demo.content.internal.domain.pages.auth;

import com.example.demo.content.internal.domain.pages.Page;
import com.example.demo.content.internal.domain.pages.Section;
import java.util.List;

/**
 * The storefront forgot-password page — its {@link #key() key} ({@code "forgot-password"}) and default
 * {@link Section}s (the marketing {@link AuthAside}). Served by {@code GET /api/frontend/pages/forgot-password} until
 * an admin saves an override.
 */
public final class ForgotPasswordPage extends Page {

    public static final String KEY = "forgot-password";

    @Override
    public String key() {
        return KEY;
    }

    @Override
    public List<Section> sections() {
        return List.of(AuthAside.forgotPassword());
    }
}
