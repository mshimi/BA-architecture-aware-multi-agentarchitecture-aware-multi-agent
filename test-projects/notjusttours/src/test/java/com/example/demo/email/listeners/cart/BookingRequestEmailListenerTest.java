package com.example.demo.email.listeners.cart;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.example.demo.cart.OrderEvent;
import com.example.demo.cart.Party;
import com.example.demo.cart.RequestedOrder;
import com.example.demo.email.application.EmailMessages;
import com.example.demo.email.application.HtmlLayout;
import com.example.demo.email.application.TemplateStore;
import com.example.demo.email.domain.EmailMessage;
import com.example.demo.email.domain.EmailSender;
import com.example.demo.email.domain.template.EmailTemplateRepository;
import com.example.demo.email.external.ContentGateway;
import com.example.demo.email.external.CustomerGateway;
import com.example.demo.email.external.IamGateway;
import com.example.demo.email.external.OrdersGateway;
import com.example.demo.email.external.SupplierGateway;
import com.example.demo.language.Language;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.money.Money;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/**
 * The ON-REQUEST conversation's mails: a submitted request mails the supplier's reservation inbox (English,
 * with the deadline and the party) AND the customer (their own language, "nothing charged yet"); the accept
 * mails the pay link; the decline carries the supplier's note; and a vanished snapshot or mailbox skips the
 * send rather than failing the listener.
 */
class BookingRequestEmailListenerTest {

    private static final UUID OWNER = UUID.randomUUID();
    private static final UUID SUPPLIER = UUID.randomUUID();
    private static final UUID ORDER = UUID.randomUUID();

    private final EmailSender sender = mock(EmailSender.class);
    private final EmailTemplateRepository repository = mock(EmailTemplateRepository.class);
    private final EmailMessages messages = new EmailMessages(new TemplateStore(repository), new HtmlLayout(),
            brandStub(), "https://notjusttours.example", "/verify-email", "/reset-password", "/change-email", "");
    private final CustomerGateway customers = mock(CustomerGateway.class);
    private final IamGateway users = mock(IamGateway.class);
    private final SupplierGateway suppliers = mock(SupplierGateway.class);
    private final OrdersGateway orders = mock(OrdersGateway.class);
    private final BookingRequestListener listener =
            new BookingRequestListener(sender, messages, users, customers, suppliers, orders);

    BookingRequestEmailListenerTest() {
        when(repository.findByKind(any())).thenReturn(Optional.empty());
    }

    private static RequestedOrder request(String status, String note, Instant confirmedUntil) {
        RequestedOrder.Line line = new RequestedOrder.Line(UUID.randomUUID(), UUID.randomUUID(),
                "luxor-day-trip", new Translated<>(Map.of(Language.ENGLISH, "Luxor Day Trip")), SUPPLIER,
                LocalDate.of(2026, 9, 14), "07:30", "Africa/Cairo", Party.of(2, List.of(7)),
                Money.of(new BigDecimal("150.00"), Currency.EUR), null, null);
        return new RequestedOrder(ORDER, "ORD-REQ001", OWNER, status,
                Instant.parse("2026-09-01T10:00:00Z"), Instant.parse("2026-09-02T10:00:00Z"),
                confirmedUntil, note, List.of(line));
    }

    @Test
    void aSubmittedRequestMailsTheSupplierAndTheCustomer() {
        when(orders.requestSnapshot(ORDER)).thenReturn(Optional.of(request("CONFIRMATION_REQUESTED", null, null)));
        when(suppliers.reservationContact(SUPPLIER))
                .thenReturn(Optional.of(new SupplierGateway.Contact("desk@suntours.example", "Sun Tours")));
        when(users.findRecipient(OWNER)).thenReturn(Optional.of(new IamGateway.Recipient("ada@example.com", "Ada")));
        when(customers.preferredLanguage(OWNER)).thenReturn(Optional.of(Language.GERMAN));

        listener.on(new OrderEvent.ConfirmationRequested(ORDER));

        ArgumentCaptor<EmailMessage> captor = ArgumentCaptor.forClass(EmailMessage.class);
        verify(sender, times(2)).send(captor.capture());
        EmailMessage supplierMail = captor.getAllValues().get(0);
        assertThat(supplierMail.to()).isEqualTo("desk@suntours.example");
        assertThat(supplierMail.subject()).contains("ORD-REQ001"); // SUPPLIER audience → English
        assertThat(supplierMail.body()).contains("Sun Tours").contains("Luxor Day Trip").contains("07:30")
                .contains("2 adults, 1 child (age 7)");
        EmailMessage customerMail = captor.getAllValues().get(1);
        assertThat(customerMail.to()).isEqualTo("ada@example.com");
        assertThat(customerMail.body()).contains("Ada").contains("ORD-REQ001"); // their own language
        assertThat(customerMail.subject()).contains("Verfügbarkeit");
    }

    @Test
    void anAcceptedRequestMailsThePayLink() {
        when(orders.requestSnapshot(ORDER)).thenReturn(Optional.of(
                request("CONFIRMED", null, Instant.parse("2026-09-04T10:00:00Z"))));
        when(users.findRecipient(OWNER)).thenReturn(Optional.of(new IamGateway.Recipient("ada@example.com", "Ada")));
        when(customers.preferredLanguage(OWNER)).thenReturn(Optional.of(Language.ENGLISH));

        listener.on(new OrderEvent.RequestAccepted(ORDER));

        ArgumentCaptor<EmailMessage> captor = ArgumentCaptor.forClass(EmailMessage.class);
        verify(sender).send(captor.capture());
        assertThat(captor.getValue().body())
                .contains("https://notjusttours.example/checkout?order=ORD-REQ001"); // the pay-later door
    }

    @Test
    void aDeclinedRequestCarriesTheSuppliersNote() {
        when(orders.requestSnapshot(ORDER)).thenReturn(Optional.of(
                request("DECLINED", "The boat is full that day.", null)));
        when(users.findRecipient(OWNER)).thenReturn(Optional.of(new IamGateway.Recipient("ada@example.com", "Ada")));
        when(customers.preferredLanguage(OWNER)).thenReturn(Optional.of(Language.ENGLISH));

        listener.on(new OrderEvent.RequestDeclined(ORDER));

        ArgumentCaptor<EmailMessage> captor = ArgumentCaptor.forClass(EmailMessage.class);
        verify(sender).send(captor.capture());
        assertThat(captor.getValue().body()).contains("The boat is full that day.");
    }

    @Test
    void aLapsedRequestStandsTheSupplierDown() {
        when(orders.requestSnapshot(ORDER)).thenReturn(Optional.of(
                request("EXPIRED", "ok", Instant.parse("2026-09-04T10:00:00Z"))));
        when(suppliers.reservationContact(SUPPLIER))
                .thenReturn(Optional.of(new SupplierGateway.Contact("desk@suntours.example", "Sun Tours")));

        listener.on(new OrderEvent.RequestLapsed(ORDER));

        ArgumentCaptor<EmailMessage> captor = ArgumentCaptor.forClass(EmailMessage.class);
        verify(sender).send(captor.capture());
        assertThat(captor.getValue().to()).isEqualTo("desk@suntours.example");
        assertThat(captor.getValue().body()).contains("release").contains("ORD-REQ001");
    }

    @Test
    void anUnansweredExpiryApologizesLikeADecline() {
        // Silence is a no: status EXPIRED, never answered (no note, no confirmed window).
        when(orders.requestSnapshot(ORDER)).thenReturn(Optional.of(request("EXPIRED", null, null)));
        when(users.findRecipient(OWNER)).thenReturn(Optional.of(new IamGateway.Recipient("ada@example.com", "Ada")));
        when(customers.preferredLanguage(OWNER)).thenReturn(Optional.of(Language.ENGLISH));

        listener.on(new OrderEvent.Expired(ORDER));

        verify(sender).send(any(EmailMessage.class));
    }

    @Test
    void anInstantOrdersExpiryHasNoSnapshotAndSendsNothing() {
        when(orders.requestSnapshot(ORDER)).thenReturn(Optional.empty());

        listener.on(new OrderEvent.Expired(ORDER));

        verifyNoInteractions(sender);
    }

    @Test
    void aVanishedSnapshotOnSubmitSkipsQuietly() {
        when(orders.requestSnapshot(ORDER)).thenReturn(Optional.empty());

        listener.on(new OrderEvent.ConfirmationRequested(ORDER));

        verifyNoInteractions(sender);
    }

    private static ContentGateway brandStub() {
        ContentGateway content = mock(ContentGateway.class);
        when(content.brand(any())).thenReturn(new ContentGateway.Brand("not just tours", "Not Just Tours GmbH",
                "Unforgettable experiences.", Optional.empty(), "support@notjusttours.test", "+49 1"));
        return content;
    }
}
