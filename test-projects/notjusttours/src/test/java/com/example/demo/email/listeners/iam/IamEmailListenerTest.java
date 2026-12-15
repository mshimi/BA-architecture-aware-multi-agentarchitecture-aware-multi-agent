package com.example.demo.email.listeners.iam;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verify;

import com.example.demo.email.application.EmailMessages;
import com.example.demo.email.external.ContentGateway;
import com.example.demo.email.application.HtmlLayout;
import com.example.demo.email.application.TemplateStore;
import com.example.demo.email.domain.template.EmailTemplateRepository;
import com.example.demo.email.external.CustomerGateway;
import com.example.demo.email.external.IamGateway;
import com.example.demo.language.Language;
import com.example.demo.email.external.ContentGateway;
import com.example.demo.email.domain.EmailMessage;
import com.example.demo.email.domain.EmailSender;
import com.example.demo.iam.IamEvent;
import com.example.demo.shared.inputs.Email;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/**
 * The two mails {@code iam} asks for — the account-verification link and the password-reset link.
 *
 * <p>Both used to reach an empty TODO, which meant no email-registered account could ever be activated and no
 * forgotten password recovered, while {@code /api/auth} answered success either way. What each test asserts is
 * therefore the one thing that matters: the token actually reaches the recipient, in a link they can click.
 *
 * <p>Lives beside the listeners it drives (they are package-private, as a reactor's entry points should be).
 */
class IamEmailListenerTest {

    private final EmailSender sender = mock(EmailSender.class);
    private final EmailTemplateRepository repository = mock(EmailTemplateRepository.class);
    private final EmailMessages messages = new EmailMessages(new TemplateStore(repository), new HtmlLayout(), brandStub(),
            "https://notjusttours.example", "/verify-email", "/reset-password", "/change-email", "");
    private final CustomerGateway customers = mock(CustomerGateway.class);
    private final IamGateway users = mock(IamGateway.class);

    IamEmailListenerTest() {
        when(repository.findByKind(any())).thenReturn(java.util.Optional.empty());
        when(customers.preferredLanguage(any())).thenReturn(java.util.Optional.of(Language.ENGLISH));
        when(users.findRecipient(any())).thenReturn(java.util.Optional.empty());
    }

    private EmailMessage sent() {
        ArgumentCaptor<EmailMessage> captor = ArgumentCaptor.forClass(EmailMessage.class);
        verify(sender).send(captor.capture());
        return captor.getValue();
    }

    @Test
    void verificationRequestSendsTheLink() {
        new EmailVerificationListener(sender, messages, customers, users).on(new IamEvent.UserAccountVerificationRequested(
                UUID.randomUUID(), new Email("ada@example.com"), "tok-1", Instant.now().plusSeconds(86_400)));

        assertThat(sent().body()).contains("/verify-email?token=tok-1");
    }

    @Test
    void resetRequestSendsTheResetLink() {
        new PasswordListener(sender, messages, customers, users).on(new IamEvent.UserPasswordResetRequested(
                UUID.randomUUID(), new Email("ada@example.com"), "tok-2", Instant.now().plusSeconds(3_600)));

        assertThat(sent().body()).contains("/reset-password?token=tok-2");
    }

    /** The change pair: the LINK goes to the new mailbox, the linkless notice to the current one. */
    @Test
    void emailChangeRequestMailsTheNewAddressTheLinkAndTheOldOneANotice() {
        when(users.findRecipient(any())).thenReturn(java.util.Optional.of(
                new IamGateway.Recipient("old@example.com", "Ada")));

        new EmailChangeListener(sender, messages, customers, users).on(new IamEvent.UserEmailChangeRequested(
                UUID.randomUUID(), new Email("new@example.com"), "tok-3", Instant.now().plusSeconds(86_400)));

        ArgumentCaptor<EmailMessage> captor = ArgumentCaptor.forClass(EmailMessage.class);
        verify(sender, org.mockito.Mockito.times(2)).send(captor.capture());
        EmailMessage confirm = captor.getAllValues().getFirst();
        EmailMessage notice = captor.getAllValues().get(1);
        assertThat(confirm.to()).isEqualTo("new@example.com");
        assertThat(confirm.body()).contains("/change-email?token=tok-3");
        assertThat(notice.to()).isEqualTo("old@example.com");
        assertThat(notice.body()).contains("new@example.com").doesNotContain("tok-3"); // linkless, on purpose
    }

    /** A vanished current mailbox skips the notice — never the confirmation the flow depends on. */
    @Test
    void aMissingOldMailboxStillGetsTheConfirmationOut() {
        new EmailChangeListener(sender, messages, customers, users).on(new IamEvent.UserEmailChangeRequested(
                UUID.randomUUID(), new Email("new@example.com"), "tok-4", Instant.now().plusSeconds(86_400)));

        assertThat(sent().to()).isEqualTo("new@example.com");
    }

    /** A brand the layout can dress a mail in — the company page is not what these tests are about. */
    private static ContentGateway brandStub() {
        ContentGateway gateway = mock(ContentGateway.class);
        when(gateway.brand(any())).thenReturn(new ContentGateway.Brand("not just tours", "Not Just Tours GmbH",
                "Unforgettable experiences.", java.util.Optional.empty(), "support@notjusttours.test", "+49 1"));
        return gateway;
    }
}
