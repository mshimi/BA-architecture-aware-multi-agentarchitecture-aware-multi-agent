package com.example.demo.email.domain.template;

import java.util.List;
import java.util.Optional;

/**
 * The saved overrides. Deliberately narrow: a mail is loaded by its kind, listed for the admin editor, and
 * saved — there is nothing else to ask of five rows keyed by an enum.
 *
 * <p>{@link #findByKind} returning empty is the ordinary state, not an error: it means nobody has edited that
 * mail and the built-in copy is still in force.
 */
public interface EmailTemplateRepository {

    Optional<EmailTemplate> findByKind(EmailTemplateKind kind);

    /** Every override that exists, for the admin list — kinds with no row are still on their defaults. */
    List<EmailTemplate> findAll();

    void save(EmailTemplate template);

    /** Drop the override so the mail returns to its built-in copy. */
    void delete(EmailTemplateKind kind);
}
