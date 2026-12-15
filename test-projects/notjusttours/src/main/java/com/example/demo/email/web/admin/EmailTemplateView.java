package com.example.demo.email.web.admin;

import com.example.demo.email.domain.template.EmailTemplateKind;
import com.example.demo.language.Language;
import com.example.demo.shared.domain.i18n.Translated;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;

/**
 * One mail as the admin editor sees it.
 *
 * <p>{@code overridden} is the field the screen is built around: false means these words are the built-in copy
 * and the row does not exist yet, which is why {@code revision}, {@code updatedAt} and {@code updatedBy} are
 * null there. An editor that could not tell the two apart would offer "reset to default" on a mail that has
 * never been changed.
 *
 * <p>{@code variables} is the kind's contract — what the editor lists as insertable, and exactly what a save
 * will accept. {@code missingLanguages} is the "still to translate" list; it is never blocking.
 */
public record EmailTemplateView(
        EmailTemplateKind kind,
        Translated<String> subject,
        Translated<String> body,
        Set<String> variables,
        Set<Language> missingLanguages,
        boolean overridden,
        Integer revision,
        Instant updatedAt,
        UUID updatedBy) {
}
