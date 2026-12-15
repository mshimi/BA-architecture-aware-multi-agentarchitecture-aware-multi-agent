package com.example.demo.email.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.example.demo.email.domain.EmailMessage;
import com.example.demo.email.domain.template.EmailTemplateKind;
import com.example.demo.email.domain.template.EmailTemplateRepository;
import com.example.demo.email.domain.template.EmailTranslations;
import com.example.demo.email.domain.template.TemplateCopy;
import com.example.demo.email.domain.template.defaults.EmailTemplateDefaults;
import com.example.demo.email.external.ContentGateway;
import com.example.demo.language.Language;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * The editor's preview — what the admin sees before publishing.
 *
 * <p>Its one interesting property is that it behaves the OPPOSITE way to a real send. A send that meets broken
 * copy falls back to the built-in wording, because a customer must never receive braces. A preview must do no
 * such thing: the admin opened it to catch exactly that mistake, and hiding it behind the default would send
 * them away believing their draft was fine.
 */
class EmailPreviewTest {

    private final EmailTemplateRepository repository = mock(EmailTemplateRepository.class);
    private final EmailMessages messages = new EmailMessages(new TemplateStore(repository), new HtmlLayout(),
            brand(), "https://notjusttours.example", "/verify-email", "/reset-password", "/change-email", "");

    @Test
    void everyPlaceholderIsFilledWithARealisticSample() {
        // Realistically SHAPED, not "x": a preview full of one-letter values makes every template look fine and
        // hides the two things a preview is for — copy that overflows, and a line that reads wrongly once a
        // real value lands in it.
        EmailMessage preview = messages.preview(EmailTemplateKind.PICKUP_DETAILS, Language.ENGLISH,
                EmailTemplateDefaults.forKind(EmailTemplateKind.PICKUP_DETAILS), null);

        assertThat(preview.body()).doesNotContain("{").contains("BKG-").contains("Steigenberger");
        assertThat(preview.hasHtml()).isTrue();
    }

    @Test
    void aBrokenPlaceholderIsShownRatherThanHiddenBehindTheDefault() {
        TemplateCopy broken = new TemplateCopy(
                EmailTranslations.same("Hi {kundenName}"),
                EmailTranslations.same("Click {verifyLink}"));

        EmailMessage preview = messages.preview(EmailTemplateKind.VERIFY_EMAIL, Language.ENGLISH, broken, null);

        assertThat(preview.subject()).isEqualTo("Hi {kundenName}");
    }

    @Test
    void theDraftIsPreviewedInTheChosenLanguage() {
        EmailMessage preview = messages.preview(EmailTemplateKind.VERIFY_EMAIL, Language.GERMAN,
                EmailTemplateDefaults.forKind(EmailTemplateKind.VERIFY_EMAIL), null);

        assertThat(preview.subject()).isEqualTo("Bestätige deine E-Mail-Adresse");
    }

    @Test
    void aTestSendAddressesTheRealInboxItWasGiven() {
        EmailMessage preview = messages.preview(EmailTemplateKind.VERIFY_EMAIL, Language.ENGLISH,
                EmailTemplateDefaults.forKind(EmailTemplateKind.VERIFY_EMAIL), "ops@notjusttours.test");

        assertThat(preview.to()).isEqualTo("ops@notjusttours.test");
    }

    private static ContentGateway brand() {
        ContentGateway gateway = mock(ContentGateway.class);
        when(gateway.brand(any())).thenReturn(new ContentGateway.Brand("not just tours", "Not Just Tours GmbH",
                "Unforgettable experiences.", Optional.empty(), "support@notjusttours.test", "+49 1"));
        return gateway;
    }
}
