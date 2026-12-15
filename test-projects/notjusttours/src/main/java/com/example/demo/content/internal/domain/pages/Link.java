package com.example.demo.content.internal.domain.pages;

import com.example.demo.shared.domain.i18n.Translated;

/**
 * A reusable link for page sections — a translatable {@code label}, its {@code href} (an internal path or an external
 * URL), and whether it opens {@code external}ly (a new tab). Editable at runtime like any other section content.
 */
public record Link(Translated<String> label, String href, boolean external) {
}
