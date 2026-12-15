package com.example.demo.email.application;

import com.example.demo.email.domain.template.EmailTemplate;
import com.example.demo.email.domain.template.EmailTemplateKind;
import com.example.demo.email.domain.template.EmailTemplateRepository;
import com.example.demo.email.domain.template.TemplateCopy;
import com.example.demo.language.Language;
import com.example.demo.shared.annotations.UseCase;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * An admin rewords one mail.
 *
 * <h2>What is validated, and why each rule exists</h2>
 * <ul>
 *   <li><strong>English is required.</strong> {@code Translated.get} falls back to English and throws when it
 *       is missing, so a row without it would not be a half-translated mail — it would be a mail that cannot be
 *       sent at all, discovered at send time.</li>
 *   <li><strong>Only the kind's declared placeholders.</strong> A typo'd {@code {userName}} renders as literal
 *       braces in somebody's inbox. Caught here, in the editor, where the person who wrote it is still looking.
 *       Checked across every language, because a mistake in the Czech body is invisible to everyone else.</li>
 *   <li><strong>The subject is one line.</strong> A newline in a mail header is header injection; SMTP would
 *       either mangle it or, worse, honour it.</li>
 * </ul>
 *
 * <p>The other eleven languages stay optional on purpose — an admin fixing an English typo should not be
 * blocked into translating the whole thing, and the fallback covers the gap until they do.
 */
@UseCase
public class SaveEmailTemplateUseCase {

    /** Long enough for any real subject, short enough that no client can push a novel into a header. */
    private static final int MAX_SUBJECT = 200;

    private final EmailTemplateRepository templates;

    SaveEmailTemplateUseCase(EmailTemplateRepository templates) {
        this.templates = templates;
    }

    public record Command(EmailTemplateKind kind, TemplateCopy copy, UUID admin) {
    }

    @Transactional
    public void execute(Command command) {
        EmailTemplateKind kind = command.kind();
        TemplateCopy copy = command.copy();
        validate(kind, copy);

        templates.findByKind(kind).ifPresentOrElse(
                existing -> existing.reword(copy, command.admin()),
                () -> templates.save(EmailTemplate.firstOverride(kind, copy, command.admin())));
        // The reword path mutates a managed entity; save it too so the event is published either way.
        templates.findByKind(kind).ifPresent(templates::save);
    }

    /** Put the mail back on its built-in copy by dropping the override. */
    @Transactional
    public void resetToDefault(EmailTemplateKind kind) {
        templates.findByKind(kind).ifPresent(existing -> templates.delete(kind));
    }

    private static void validate(EmailTemplateKind kind, TemplateCopy copy) {
        if (copy.subject().getExact(Language.ENGLISH).filter(text -> !text.isBlank()).isEmpty()
                || copy.body().getExact(Language.ENGLISH).filter(text -> !text.isBlank()).isEmpty()) {
            throw new InvalidEmailTemplate("English is required — it is the fallback every other language uses");
        }

        Set<String> unknown = new TreeSet<>(copy.placeholdersUsed());
        unknown.removeAll(kind.variables());
        if (!unknown.isEmpty()) {
            throw new InvalidEmailTemplate(kind + " has no " + unknown
                    + " to substitute — it offers " + new TreeSet<>(kind.variables()));
        }

        for (Language language : Language.values()) {
            String subject = copy.subject().getExact(language).orElse("");
            if (subject.contains("\n") || subject.contains("\r")) {
                throw new InvalidEmailTemplate("the " + language.code() + " subject must be a single line");
            }
            if (subject.length() > MAX_SUBJECT) {
                throw new InvalidEmailTemplate("the " + language.code() + " subject is longer than "
                        + MAX_SUBJECT + " characters");
            }
        }
    }

    /** A well-formed request the template rules refuse — mapped to 422 by the module's advice. */
    public static class InvalidEmailTemplate extends RuntimeException {
        public InvalidEmailTemplate(String message) {
            super(message);
        }
    }
}
