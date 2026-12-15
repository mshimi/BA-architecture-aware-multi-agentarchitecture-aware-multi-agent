package com.example.demo.email.web.admin;

import com.example.demo.email.domain.template.TemplateCopy;
import com.example.demo.shared.domain.i18n.Translated;
import jakarta.validation.constraints.NotNull;

/**
 * New wording for one mail — the whole copy, both fields, every language the admin is keeping.
 *
 * <p>A PUT of the complete copy rather than a patch per language: the subject and body of one language are
 * edited together and mean nothing apart, and a patch would let two admins each save "their" language onto a
 * body the other had already replaced.
 */
record EmailTemplateRequest(@NotNull Translated<String> subject, @NotNull Translated<String> body) {

    TemplateCopy toCopy() {
        return new TemplateCopy(subject, body);
    }
}
