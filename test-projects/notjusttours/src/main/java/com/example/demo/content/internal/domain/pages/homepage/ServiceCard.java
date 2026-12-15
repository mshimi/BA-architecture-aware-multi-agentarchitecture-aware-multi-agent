package com.example.demo.content.internal.domain.pages.homepage;

import com.example.demo.content.internal.domain.pages.Image;
import com.example.demo.content.internal.domain.pages.Link;
import com.example.demo.shared.domain.i18n.Translated;

/**
 * One card in the {@link Services} section — independently hideable via {@code visible}, with a {@code background}
 * {@link Image}, a CTA {@link Link} and translatable {@code title} / {@code description}. Cards live in a list on the
 * section, so they can be added, removed and reordered at runtime through the admin edit.
 */
public record ServiceCard(boolean visible, Image background, Link link, Translated<String> title,
        Translated<String> description) {
}
