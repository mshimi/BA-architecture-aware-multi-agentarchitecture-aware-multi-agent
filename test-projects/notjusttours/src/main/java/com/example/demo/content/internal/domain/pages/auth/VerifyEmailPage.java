package com.example.demo.content.internal.domain.pages.auth;

import com.example.demo.content.internal.domain.pages.Page;
import com.example.demo.content.internal.domain.pages.Section;
import java.util.List;

/**
 * The storefront email-verification page — its {@link #key() key} ({@code "verify-email"}) and default
 * {@link Section}s. Served by {@code GET /api/frontend/pages/verify-email} until an admin saves an override.
 *
 * <p>Unlike every other auth page this one ships <strong>two</strong> {@link AuthAside}s, because the single
 * {@code /verify-email} route renders a different poster depending on whether the token verified. They are told apart
 * by their section {@link Section#key() key} — {@link AuthAside#KEY_SUCCESS} and {@link AuthAside#KEY_ERROR} — which
 * is precisely what a section key is for (a page may carry two sections of the same type). The storefront picks the
 * one matching the outcome; the admin edits both, and can hide either independently.
 */
public final class VerifyEmailPage extends Page {

    public static final String KEY = "verify-email";

    @Override
    public String key() {
        return KEY;
    }

    @Override
    public List<Section> sections() {
        return List.of(AuthAside.verifyEmailSuccess(), AuthAside.verifyEmailError());
    }
}
