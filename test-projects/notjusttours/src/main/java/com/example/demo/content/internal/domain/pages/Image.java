package com.example.demo.content.internal.domain.pages;

import com.example.demo.shared.domain.i18n.Translated;
import java.util.UUID;

/**
 * A reusable image reference for page sections — the media {@code id} (the uploaded image) plus translatable
 * {@code alt} text. {@code id} is {@code null} until an admin picks an image; editable at runtime like any other
 * section content, so a section's background or card image can be changed without a deploy.
 */
public record Image(UUID id, Translated<String> alt) {
}
