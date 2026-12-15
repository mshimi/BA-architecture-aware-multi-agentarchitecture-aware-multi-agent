package com.example.demo.email.domain.template;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.email.domain.template.defaults.EmailTemplateDefaults;
import com.example.demo.language.Language;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/**
 * The built-in copy every mail ships with, checked the way it will actually be used.
 *
 * <p>This is the test that makes the whole feature safe. The defaults are the fallback the renderer drops to
 * when saved copy is broken — so if a default is itself broken there is nothing behind it, and the failure
 * lands on a customer's verification mail rather than in a build. It is also 120 hand-written strings across
 * twelve languages, which is exactly the kind of thing a typo hides in: {@code {verifyLink}} misspelt in the
 * Czech body is invisible to everyone who does not read Czech.
 */
class EmailTemplateDefaultsTest {

    @ParameterizedTest
    @EnumSource(EmailTemplateKind.class)
    void everyKindShipsCopyInEveryLanguage(EmailTemplateKind kind) {
        TemplateCopy copy = EmailTemplateDefaults.forKind(kind);

        assertThat(copy.missingLanguages())
                .as("%s must ship copy in all 12 languages — a gap silently falls back to English", kind)
                .isEmpty();
    }

    @ParameterizedTest
    @EnumSource(EmailTemplateKind.class)
    void everyKindUsesOnlyThePlaceholdersItDeclares(EmailTemplateKind kind) {
        // A placeholder the kind does not declare is one nothing will ever substitute — it would reach the
        // reader as literal braces, and only in the language that has the typo.
        assertThat(EmailTemplateDefaults.forKind(kind).placeholdersUsed())
                .as("%s copy may only use %s", kind, kind.variables())
                .isSubsetOf(kind.variables());
    }

    @ParameterizedTest
    @EnumSource(EmailTemplateKind.class)
    void everyLanguageRendersWithNoBracesLeftBehind(EmailTemplateKind kind) {
        Map<String, String> model = kind.variables().stream()
                .collect(Collectors.toMap(name -> name, name -> "<" + name + ">"));
        TemplateCopy copy = EmailTemplateDefaults.forKind(kind);

        for (Language language : Language.values()) {
            assertThat(TemplateCopy.fill(copy.subjectIn(language), model))
                    .as("%s subject in %s", kind, language)
                    .doesNotContain("{").doesNotContain("}").isNotBlank();
            assertThat(TemplateCopy.fill(copy.bodyIn(language), model))
                    .as("%s body in %s", kind, language)
                    .doesNotContain("{").doesNotContain("}").isNotBlank();
        }
    }

    @ParameterizedTest
    @EnumSource(EmailTemplateKind.class)
    void everySubjectIsASingleLine(EmailTemplateKind kind) {
        // A newline in a subject is a mail header injection; SMTP either mangles it or honours it.
        TemplateCopy copy = EmailTemplateDefaults.forKind(kind);

        for (Language language : Language.values()) {
            assertThat(copy.subjectIn(language)).as("%s subject in %s", kind, language).doesNotContain("\n");
        }
    }

    @ParameterizedTest
    @EnumSource(EmailTemplateKind.class)
    void theTwoRecoveryMailsAlwaysCarryTheirLink(EmailTemplateKind kind) {
        // Verification and reset are account-recovery paths: copy without the link is a dead end for the
        // reader, in whichever language dropped it.
        String link = switch (kind) {
            case VERIFY_EMAIL -> "{verifyLink}";
            case PASSWORD_RESET -> "{resetLink}";
            default -> null;
        };
        if (link == null) {
            return;
        }
        TemplateCopy copy = EmailTemplateDefaults.forKind(kind);

        for (Language language : Language.values()) {
            assertThat(copy.bodyIn(language)).as("%s body in %s", kind, language).contains(link);
        }
    }
}
