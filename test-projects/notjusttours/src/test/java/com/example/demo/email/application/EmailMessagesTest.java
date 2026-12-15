package com.example.demo.email.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.example.demo.email.external.ContentGateway;
import com.example.demo.email.domain.EmailMessage;
import com.example.demo.email.domain.template.EmailTemplate;
import com.example.demo.email.domain.template.EmailTemplateKind;
import com.example.demo.email.domain.template.EmailTemplateRepository;
import com.example.demo.email.domain.template.EmailTranslations;
import com.example.demo.email.domain.template.TemplateCopy;
import com.example.demo.language.Language;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Composing a message from the template in force.
 *
 * <p>Three things carry the weight. The <strong>link</strong>, because these two mails are the only way into a
 * pending or locked-out account. The <strong>language</strong>, because picking the wrong one is silent — the
 * mail sends, it is simply unreadable to the person who got it. And the <strong>fallback</strong>: an admin can
 * now break the copy, and the one outcome that must never happen is a customer receiving literal braces.
 */
class EmailMessagesTest {

    private final EmailTemplateRepository repository = mock(EmailTemplateRepository.class);
    private final TemplateStore store = new TemplateStore(repository);
    private final EmailMessages messages =
            new EmailMessages(store, new HtmlLayout(), brandStub(), "https://notjusttours.example", "/verify-email", "/reset-password", "/change-email", "");

    private EmailMessages unconfigured() {
        return new EmailMessages(store, new HtmlLayout(), brandStub(), "", "/verify-email", "/reset-password", "/change-email", "");
    }

    // ── the link ─────────────────────────────────────────────────────────────────────────────────────────

    @Test
    void verificationCarriesAClickableFrontendLinkWithTheToken() {
        when(repository.findByKind(any())).thenReturn(Optional.empty());

        EmailMessage message = messages.verifyEmail("ada@example.com", Language.ENGLISH, "Ada",
                "tok-123", Instant.now().plus(Duration.ofHours(24)));

        assertThat(message.to()).isEqualTo("ada@example.com");
        assertThat(message.subject()).contains("Confirm");
        assertThat(message.body())
                .contains("https://notjusttours.example/verify-email?token=tok-123")
                .contains("Ada");
    }

    @Test
    void resetCarriesTheResetRouteAndItsOwnToken() {
        when(repository.findByKind(any())).thenReturn(Optional.empty());

        assertThat(messages.resetPassword("ada@example.com", Language.ENGLISH, "Ada", "reset-abc",
                Instant.now().plus(Duration.ofHours(1))).body())
                .contains("https://notjusttours.example/reset-password?token=reset-abc");
    }

    @Test
    void aBlankFrontendUrlStillProducesAUsableLocalLink() {
        when(repository.findByKind(any())).thenReturn(Optional.empty());

        assertThat(unconfigured().verifyEmail("ada@example.com", Language.ENGLISH, "Ada", "t",
                Instant.now().plusSeconds(3600)).body())
                .contains("http://localhost:3000/verify-email?token=t");
    }

    // ── the language ─────────────────────────────────────────────────────────────────────────────────────

    @Test
    void aGermanReaderGetsTheGermanCopy() {
        when(repository.findByKind(any())).thenReturn(Optional.empty());

        EmailMessage message = messages.verifyEmail("ada@example.com", Language.GERMAN, "Ada", "t",
                Instant.now().plusSeconds(3600));

        assertThat(message.subject()).isEqualTo("Bestätige deine E-Mail-Adresse");
        assertThat(message.body()).contains("willkommen bei Not Just Tours");
    }

    @Test
    void noKnownLanguageFallsBackToEnglishRatherThanFailing() {
        // The ordinary case for a brand-new registration: the customer profile that holds the preference may
        // not exist yet when the verification mail goes out.
        when(repository.findByKind(any())).thenReturn(Optional.empty());

        assertThat(messages.verifyEmail("ada@example.com", null, "Ada", "t", Instant.now().plusSeconds(60))
                .subject()).isEqualTo("Confirm your email address");
    }

    @Test
    void theStaffAlertIsAlwaysEnglishBecauseAnInboxHasNoLanguage() {
        when(repository.findByKind(any())).thenReturn(Optional.empty());

        EmailMessage alert = messages.newTicketAlert("support@notjusttours.example", "Lost item", "BOOKING");

        assertThat(alert.to()).isEqualTo("support@notjusttours.example");
        assertThat(alert.subject()).isEqualTo("New support ticket: Lost item");
        assertThat(alert.body()).contains("BOOKING");
    }

    // ── the admin's override, and the net under it ───────────────────────────────────────────────────────

    @Test
    void anAdminsWordingIsUsedInsteadOfTheBuiltInCopy() {
        given(EmailTemplateKind.VERIFY_EMAIL, new TemplateCopy(
                EmailTranslations.same("Almost there, {displayName}"),
                EmailTranslations.same("Tap {verifyLink} before {validUntil}.")));

        EmailMessage message = messages.verifyEmail("ada@example.com", Language.ENGLISH, "Ada", "tok-9",
                Instant.now().plusSeconds(3600));

        assertThat(message.subject()).isEqualTo("Almost there, Ada");
        assertThat(message.body()).contains("?token=tok-9");
    }

    @Test
    void copyThatNamesAnUnknownPlaceholderFallsBackToTheBuiltInInsteadOfSendingBraces() {
        // The reason the whole fallback exists. A saved template referencing something nothing supplies would
        // otherwise reach the customer as literal braces — on the one mail that activates their account.
        given(EmailTemplateKind.VERIFY_EMAIL, new TemplateCopy(
                EmailTranslations.same("Hello {kundenName}"),
                EmailTranslations.same("Click {verifyLink}")));

        EmailMessage message = messages.verifyEmail("ada@example.com", Language.ENGLISH, "Ada", "tok-9",
                Instant.now().plusSeconds(3600));

        assertThat(message.subject()).isEqualTo("Confirm your email address"); // the shipped copy
        assertThat(message.body()).doesNotContain("{").contains("?token=tok-9");
    }

    // ── the model ────────────────────────────────────────────────────────────────────────────────────────

    @Test
    void pickupDetailsReadLikeSomethingATravellerCanUse() {
        when(repository.findByKind(any())).thenReturn(Optional.empty());

        EmailMessage message = messages.pickupDetails("ada@example.com", Language.ENGLISH, "Ada", "BKG-123456",
                LocalDateTime.of(2026, 8, 14, 7, 30), "Steigenberger Al Dau", "main lobby");

        assertThat(message.subject()).contains("BKG-123456");
        assertThat(message.body())
                .contains("Ada")
                .contains("BKG-123456")
                .contains("7:30")
                .contains("Steigenberger Al Dau (main lobby)");
    }

    @Test
    void aMissingNameFallsBackToTheAddressRatherThanAnEnglishWord() {
        // "Hello there," in a Russian mail would be worse than no greeting; the local part is language-neutral.
        when(repository.findByKind(any())).thenReturn(Optional.empty());

        assertThat(messages.pickupDetails("ada@example.com", Language.RUSSIAN, null, "BKG-9",
                LocalDateTime.of(2026, 8, 14, 7, 30), "Marina Gate", null).body())
                .contains("ada")
                .contains("Marina Gate")
                .doesNotContain("(");  // no empty parenthetical where the description would have gone
    }

    private void given(EmailTemplateKind kind, TemplateCopy copy) {
        EmailTemplate saved = EmailTemplate.firstOverride(kind, copy, UUID.randomUUID());
        when(repository.findByKind(kind)).thenReturn(Optional.of(saved));
        store.evictAll();
    }

    /** A brand the layout can dress a mail in — the company page is not what these tests are about. */
    private static ContentGateway brandStub() {
        ContentGateway gateway = mock(ContentGateway.class);
        when(gateway.brand(any())).thenReturn(new ContentGateway.Brand("not just tours", "Not Just Tours GmbH",
                "Unforgettable experiences.", java.util.Optional.empty(), "support@notjusttours.test", "+49 1"));
        return gateway;
    }
}
