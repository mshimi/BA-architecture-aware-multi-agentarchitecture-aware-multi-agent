package com.example.demo.email.listeners.support;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.never;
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
import com.example.demo.support.SupportEvent;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/**
 * The two mails {@code support} asks for — the customer's copy of an admin reply, and the staff alert when a
 * customer opens a ticket.
 *
 * <p>Every case here is a deliberate SKIP as much as a send. A reply with no address on the event, a ticket an
 * admin opened themselves, an unconfigured staff inbox: each must go quietly nowhere. The last one especially —
 * throwing on a blank inbox would leave the event publication retrying a configuration mistake forever.
 *
 * <p>Lives beside the listener it drives (package-private, as a reactor's entry points should be).
 */
class SupportEmailListenerTest {

    private final EmailSender sender = mock(EmailSender.class);
    private final EmailTemplateRepository repository = mock(EmailTemplateRepository.class);
    private final EmailMessages messages = new EmailMessages(new TemplateStore(repository), new HtmlLayout(), brandStub(),
            "https://notjusttours.example", "/verify-email", "/reset-password", "/change-email", "");
    private final CustomerGateway customers = mock(CustomerGateway.class);
    private final IamGateway users = mock(IamGateway.class);

    SupportEmailListenerTest() {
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
    void adminReplyEmailsTheCustomerButOnlyWithAKnownAddress() {
        SupportListener listener = new SupportListener(sender, messages, customers, users, "support@notjusttours.example");

        listener.on(new SupportEvent.AdminReplied(
                UUID.randomUUID(), UUID.randomUUID(), null, UUID.randomUUID(), "hello"));
        verify(sender, never()).send(any()); // no address on the event

        listener.on(new SupportEvent.AdminReplied(
                UUID.randomUUID(), UUID.randomUUID(), "ada@example.com", UUID.randomUUID(), "we refunded you"));
        assertThat(sent().to()).isEqualTo("ada@example.com");
    }

    @Test
    void customerTicketAlertsStaffButAnAdminOpenedOneDoesNot() {
        SupportListener listener = new SupportListener(sender, messages, customers, users, "support@notjusttours.example");

        listener.on(new SupportEvent.TicketOpened(
                UUID.randomUUID(), UUID.randomUUID(), "Admin note", "OTHER", true));
        verify(sender, never()).send(any());

        listener.on(new SupportEvent.TicketOpened(
                UUID.randomUUID(), UUID.randomUUID(), "Lost item", "BOOKING", false));
        assertThat(sent().to()).isEqualTo("support@notjusttours.example");
    }

    @Test
    void anUnconfiguredStaffInboxSkipsRatherThanFailingTheListener() {
        new SupportListener(sender, messages, customers, users, "").on(new SupportEvent.TicketOpened(
                UUID.randomUUID(), UUID.randomUUID(), "Lost item", "BOOKING", false));

        verify(sender, never()).send(any()); // and no exception — the publication must not retry forever
    }

    /** A brand the layout can dress a mail in — the company page is not what these tests are about. */
    private static ContentGateway brandStub() {
        ContentGateway gateway = mock(ContentGateway.class);
        when(gateway.brand(any())).thenReturn(new ContentGateway.Brand("not just tours", "Not Just Tours GmbH",
                "Unforgettable experiences.", java.util.Optional.empty(), "support@notjusttours.test", "+49 1"));
        return gateway;
    }
}
