package com.example.demo.email.domain.template;

/**
 * An admin changed one mail's wording. Module-internal: nothing outside {@code email} has any use for it, and
 * the renderer's cache is the only listener — a reworded template must reach the next mail, not the next
 * restart.
 */
public record EmailTemplateSaved(EmailTemplateKind kind) {
}
