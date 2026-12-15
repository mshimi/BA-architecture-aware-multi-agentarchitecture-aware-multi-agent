package com.example.demo.email.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.example.demo.email.domain.EmailMessage;
import com.example.demo.email.domain.template.EmailTemplateRepository;
import com.example.demo.email.external.ContentGateway;
import com.example.demo.language.Language;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * The HTML alternative.
 *
 * <p>The escaping cases are the reason this file exists. {@code {excerpt}} is text a CUSTOMER typed into a
 * support ticket and {@code {pickupPoint}} comes from editable content — in a plain-text mail that is inert, but
 * the HTML part is markup we send in our own name, so anything substituted into it has to be neutralised. The
 * rest asserts the two properties every one of these mails must keep: a plain part always travels with the
 * HTML one, and the link survives into both.
 */
class HtmlPartTest {

    private final EmailTemplateRepository repository = mock(EmailTemplateRepository.class);
    private final EmailMessages messages = new EmailMessages(new TemplateStore(repository), new HtmlLayout(),
            brand(), "https://notjusttours.example", "/verify-email", "/reset-password", "/change-email", "");

    @Test
    void theHtmlPartNeverTravelsWithoutThePlainOne() {
        EmailMessage message = messages.verifyEmail("ada@example.com", Language.ENGLISH, "Ada", "tok-1",
                Instant.now().plusSeconds(3600));

        assertThat(message.hasHtml()).isTrue();
        assertThat(message.body()).isNotBlank().doesNotContain("<");   // still readable as text
        assertThat(message.html()).contains("<!DOCTYPE html>");
    }

    @Test
    void aLinkOnItsOwnLineBecomesTheCallToAction() {
        // The templates put the link on its own line, so the HTML part gets a button for free — and the URL is
        // printed under it too, for anyone who cannot or will not click.
        EmailMessage message = messages.verifyEmail("ada@example.com", Language.ENGLISH, "Ada", "tok-1",
                Instant.now().plusSeconds(3600));

        assertThat(message.html())
                .contains("href=\"https://notjusttours.example/verify-email?token=tok-1\"")
                .contains("border-radius:999px");   // the button cell, not a bare anchor
    }

    @Test
    void markupInCustomerWrittenTextIsNeutralised() {
        // A support ticket saying "<script>…" must arrive as those characters, not as a script tag.
        EmailMessage message = messages.supportReplied("ada@example.com", Language.ENGLISH, "Ada",
                "<script>alert('x')</script> & \"quoted\"");

        assertThat(message.html())
                .doesNotContain("<script>")
                .contains("&lt;script&gt;")
                .contains("&amp;");
        assertThat(message.body()).contains("<script>"); // the plain part is inert, and stays verbatim
    }

    @Test
    void theBrandComesFromTheCompanyPageRatherThanFromCode() {
        EmailMessage message = messages.verifyEmail("ada@example.com", Language.ENGLISH, "Ada", "t",
                Instant.now().plusSeconds(60));

        assertThat(message.html())
                .contains("not just tours")            // the wordmark
                .contains("Not Just Tours GmbH")       // the legal line in the footer
                .contains("support@notjusttours.test");
    }

    @Test
    void withNoPublicApiOriginTheWordmarkIsTextAndNoImageIsEmbedded() {
        // Also what a client that blocks images shows, which is most of them on first open.
        EmailMessage message = messages.verifyEmail("ada@example.com", Language.ENGLISH, "Ada", "t",
                Instant.now().plusSeconds(60));

        assertThat(message.html()).doesNotContain("<img");
    }

    private static ContentGateway brand() {
        ContentGateway gateway = mock(ContentGateway.class);
        when(gateway.brand(any())).thenReturn(new ContentGateway.Brand("not just tours", "Not Just Tours GmbH",
                "Unforgettable experiences.", Optional.empty(), "support@notjusttours.test", "+49 1"));
        return gateway;
    }
}
