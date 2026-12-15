package com.example.demo.email.web.admin;

import com.example.demo.email.domain.template.TemplateCopy;
import com.example.demo.language.Language;
import com.example.demo.shared.domain.i18n.Translated;
import jakarta.validation.constraints.NotNull;

/**
 * Preview (or test-send) the copy currently in the editor — which is the point: it is the UNSAVED draft that
 * needs looking at. The language chooses which translation to render; {@code to} is only used by the test-send.
 */
record EmailPreviewRequest(@NotNull Translated<String> subject, @NotNull Translated<String> body,
        Language language, String to) {

    TemplateCopy toCopy() {
        return new TemplateCopy(subject, body);
    }
}
