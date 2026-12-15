package com.example.demo.email.listeners.fulfilment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.demo.email.application.EmailMessages;
import com.example.demo.email.application.HtmlLayout;
import com.example.demo.email.application.TemplateStore;
import com.example.demo.email.domain.EmailMessage;
import com.example.demo.email.domain.EmailSender;
import com.example.demo.email.domain.template.EmailTemplateRepository;
import com.example.demo.email.external.ContentGateway;
import com.example.demo.email.domain.EmailAttachment;
import com.example.demo.email.external.CustomerGateway;
import com.example.demo.email.external.FulfilmentGateway;
import com.example.demo.email.external.IamGateway;
import com.example.demo.email.external.SupplierGateway;
import com.example.demo.fulfilment.FulfilmentEvent;
import com.example.demo.fulfilment.RideEvent;
import com.example.demo.language.Language;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.money.Money;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/**
 * The first mail of a purchase — a {@code BookingCreated} sends the confirmation to the owner's resolved
 * address, in their own language, with the reference / order / total on it. And the deliberate skip: an
 * account that is gone (or addressless) goes quietly nowhere rather than making the publication retry forever.
 */
class FulfilmentEmailListenerTest {

    private static final UUID OWNER = UUID.randomUUID();

    private final EmailSender sender = mock(EmailSender.class);
    private final EmailTemplateRepository repository = mock(EmailTemplateRepository.class);
    private final EmailMessages messages = new EmailMessages(new TemplateStore(repository), new HtmlLayout(),
            brandStub(), "https://notjusttours.example", "/verify-email", "/reset-password", "/change-email", "");
    private final CustomerGateway customers = mock(CustomerGateway.class);
    private final IamGateway users = mock(IamGateway.class);
    private final SupplierGateway suppliers = mock(SupplierGateway.class);
    private final FulfilmentGateway vouchers = mock(FulfilmentGateway.class);
    private final FulfilmentListener listener =
            new FulfilmentListener(sender, messages, users, customers, suppliers, vouchers);

    FulfilmentEmailListenerTest() {
        when(repository.findByKind(any())).thenReturn(Optional.empty());
        // Default: no voucher. Each test that cares about the attachment says so.
        when(vouchers.voucher(any(), any(), any())).thenReturn(Optional.empty());
    }

    private static FulfilmentEvent.BookingCreated bookingCreated() {
        return new FulfilmentEvent.BookingCreated("BKG-MAIL1", UUID.randomUUID(), UUID.randomUUID(),
                "ORD-MAIL01", UUID.randomUUID(), OWNER, "EXCURSION",
                Money.of(new BigDecimal("184.50"), Currency.EUR),
                Money.of(new BigDecimal("178.90"), Currency.EUR),
                new BigDecimal("178.90"), null, "cs_test_mail", Instant.now(), List.of());
    }

    @Test
    void aNewBookingConfirmsToTheOwnersAddressInTheirLanguage() {
        when(users.findRecipient(OWNER)).thenReturn(Optional.of(new IamGateway.Recipient("ada@example.com", "Ada")));
        when(customers.preferredLanguage(OWNER)).thenReturn(Optional.of(Language.GERMAN));

        listener.on(bookingCreated());

        ArgumentCaptor<EmailMessage> captor = ArgumentCaptor.forClass(EmailMessage.class);
        verify(sender).send(captor.capture());
        EmailMessage mail = captor.getValue();
        assertThat(mail.to()).isEqualTo("ada@example.com");
        assertThat(mail.subject()).contains("BKG-MAIL1").contains("bestätigt"); // the recipient's own language
        assertThat(mail.body()).contains("Ada").contains("ORD-MAIL01").contains("184.50 EUR");
    }

    @Test
    void aMovedMeetingPointMailsTheNewPointInTheOwnersLanguage() {
        when(users.findRecipient(OWNER)).thenReturn(Optional.of(new IamGateway.Recipient("ada@example.com", "Ada")));
        when(customers.preferredLanguage(OWNER)).thenReturn(Optional.of(Language.GERMAN));

        listener.on(new com.example.demo.fulfilment.TripEvent.MeetingPointChanged("BKG-MEET1", OWNER,
                new com.example.demo.shared.domain.i18n.Translated<>(java.util.Map.of(
                        Language.ENGLISH, "Marina gate 4", Language.GERMAN, "Marina Tor 4")),
                "El Corniche 12, Hurghada", Instant.now()));

        ArgumentCaptor<EmailMessage> captor = ArgumentCaptor.forClass(EmailMessage.class);
        verify(sender).send(captor.capture());
        EmailMessage mail = captor.getValue();
        assertThat(mail.subject()).contains("BKG-MEET1").contains("Treffpunkt");
        // The point in THEIR language, with the map address beside it — where to go, not just that it moved.
        assertThat(mail.body()).contains("Marina Tor 4").contains("El Corniche 12, Hurghada");
    }

    @Test
    void aCompletedTripInvitesTheReviewWithTheDirectLink() {
        when(users.findRecipient(OWNER)).thenReturn(Optional.of(new IamGateway.Recipient("ada@example.com", "Ada")));
        when(customers.preferredLanguage(OWNER)).thenReturn(Optional.of(Language.FRENCH));

        listener.on(new com.example.demo.fulfilment.TripEvent.TripCompleted(
                "BKG-MAIL2", UUID.randomUUID(), OWNER, Instant.now()));

        ArgumentCaptor<EmailMessage> captor = ArgumentCaptor.forClass(EmailMessage.class);
        verify(sender).send(captor.capture());
        EmailMessage mail = captor.getValue();
        assertThat(mail.to()).isEqualTo("ada@example.com");
        assertThat(mail.subject()).contains("Ada").contains("excursion"); // the French subject, greeting inline
        assertThat(mail.body())
                .contains("BKG-MAIL2")
                .contains("https://notjusttours.example/review/BKG-MAIL2"); // the door straight to the form
    }

    @Test
    void aCompletedRideInvitesTheSameReviewOncePerLeg() {
        when(users.findRecipient(OWNER)).thenReturn(Optional.of(new IamGateway.Recipient("ada@example.com", "Ada")));
        when(customers.preferredLanguage(OWNER)).thenReturn(Optional.of(Language.ENGLISH));

        // The transfer twin — the same invitation template, per completed leg (a round trip mails twice).
        listener.on(new com.example.demo.fulfilment.RideEvent.RideCompleted(
                "BKG-MAIL9", UUID.randomUUID(), UUID.randomUUID(), OWNER, Instant.now()));

        ArgumentCaptor<EmailMessage> captor = ArgumentCaptor.forClass(EmailMessage.class);
        verify(sender).send(captor.capture());
        EmailMessage mail = captor.getValue();
        assertThat(mail.to()).isEqualTo("ada@example.com");
        assertThat(mail.body())
                .contains("BKG-MAIL9")
                .contains("https://notjusttours.example/review/BKG-MAIL9"); // the page opens whichever legs ran
    }

    @Test
    void anOrganisedPickupTimeMailsTheDetailsInTheRecipientsLanguage() {
        when(users.findRecipient(OWNER)).thenReturn(Optional.of(new IamGateway.Recipient("ada@example.com", "Ada")));
        when(customers.preferredLanguage(OWNER)).thenReturn(Optional.of(Language.GERMAN));

        listener.on(new com.example.demo.fulfilment.TripEvent.PickupTimeSet(
                "BKG-MAIL3", OWNER,
                java.time.LocalDateTime.of(2026, 8, 14, 7, 30),
                new com.example.demo.shared.domain.i18n.Translated<>(java.util.Map.of(
                        Language.ENGLISH, "Steigenberger Al Dau Beach Hotel",
                        Language.GERMAN, "Steigenberger Al Dau Strandhotel")),
                Instant.now()));

        ArgumentCaptor<EmailMessage> captor = ArgumentCaptor.forClass(EmailMessage.class);
        verify(sender).send(captor.capture());
        EmailMessage mail = captor.getValue();
        assertThat(mail.subject()).contains("BKG-MAIL3").contains("Abholung"); // the German pickup subject
        assertThat(mail.body())
                .contains("Steigenberger Al Dau Strandhotel") // the place in the recipient's own language
                .contains("07:30");
    }

    @Test
    void aRidePickupTimeMailsTheSameDetails() {
        when(users.findRecipient(OWNER)).thenReturn(Optional.of(new IamGateway.Recipient("ada@example.com", "Ada")));
        when(customers.preferredLanguage(OWNER)).thenReturn(Optional.of(Language.ENGLISH));

        listener.on(new com.example.demo.fulfilment.RideEvent.PickupTimeSet(
                "BKG-MAIL4", UUID.randomUUID(), OWNER,
                java.time.LocalDateTime.of(2026, 8, 19, 23, 20),
                new com.example.demo.shared.domain.i18n.Translated<>(java.util.Map.of(
                        Language.ENGLISH, "Steigenberger Golf Resort El Gouna")),
                Instant.now()));

        ArgumentCaptor<EmailMessage> captor = ArgumentCaptor.forClass(EmailMessage.class);
        verify(sender).send(captor.capture());
        assertThat(captor.getValue().body()).contains("Steigenberger Golf Resort El Gouna").contains("11:20");
    }

    @Test
    void aGoneOrAddresslessOwnerSkipsTheSendQuietly() {
        when(users.findRecipient(OWNER)).thenReturn(Optional.empty());

        listener.on(bookingCreated());
        listener.on(new com.example.demo.fulfilment.TripEvent.TripCompleted(
                "BKG-MAIL2", UUID.randomUUID(), OWNER, Instant.now()));

        verify(sender, never()).send(any());
    }

    private static RideEvent.RideCancelled rideCancelled(UUID supplierId, boolean supplierAlreadyInformed) {
        return new RideEvent.RideCancelled("BKG-MAIL5", UUID.randomUUID(), UUID.randomUUID(), OWNER,
                supplierId,
                Money.of(new BigDecimal("80.00"), Currency.EUR), null,
                Money.of(new BigDecimal("120.00"), Currency.EUR),
                Money.of(new BigDecimal("230.00"), Currency.EUR),
                supplierAlreadyInformed, false,
                UUID.randomUUID(), RideEvent.Role.ADMIN, "storm", Instant.now());
    }

    @Test
    void aCancelledRideStandsTheSupplierDownAtTheirReservationInbox() {
        UUID supplierId = UUID.randomUUID();
        when(suppliers.reservationContact(supplierId)).thenReturn(Optional.of(
                new SupplierGateway.Contact("dispatch@suntours.example", "Hurghada Sun Tours")));

        listener.on(rideCancelled(supplierId, true));

        ArgumentCaptor<EmailMessage> captor = ArgumentCaptor.forClass(EmailMessage.class);
        verify(sender).send(captor.capture());
        EmailMessage mail = captor.getValue();
        assertThat(mail.to()).isEqualTo("dispatch@suntours.example");
        assertThat(mail.subject()).contains("BKG-MAIL5").contains("do not dispatch"); // English, always
        assertThat(mail.body())
                .contains("Hurghada Sun Tours")
                .contains("Still payable to you despite the cancellation: 120.00 EUR")
                .contains("Released by this cancellation: 230.00 EUR");
    }

    @Test
    void aCancelledTripStandsTheSupplierDownTheSameWay() {
        UUID supplierId = UUID.randomUUID();
        when(suppliers.reservationContact(supplierId)).thenReturn(Optional.of(
                new SupplierGateway.Contact("dispatch@suntours.example", "Hurghada Sun Tours")));

        listener.on(new com.example.demo.fulfilment.TripEvent.TripCancelled("BKG-MAIL6", UUID.randomUUID(),
                UUID.randomUUID(), OWNER, supplierId,
                null, null, null, null, false, true, true,
                UUID.randomUUID(), com.example.demo.fulfilment.TripEvent.Role.CUSTOMER, null, Instant.now()));

        ArgumentCaptor<EmailMessage> captor = ArgumentCaptor.forClass(EmailMessage.class);
        verify(sender).send(captor.capture());
        assertThat(captor.getValue().subject()).contains("BKG-MAIL6");
        // No figures on the event — the settlement block says so instead of printing blank lines.
        assertThat(captor.getValue().body()).contains("Nothing remains payable on this booking.");
    }

    @Test
    void aSupplierWhoNeverHeldTheBookingGetsNoWord() {
        listener.on(rideCancelled(UUID.randomUUID(), false));

        verify(sender, never()).send(any());
        verify(suppliers, never()).reservationContact(any()); // not even looked up
    }

    @Test
    void aGoneOrAddresslessSupplierSkipsTheNoticeQuietly() {
        UUID supplierId = UUID.randomUUID();
        when(suppliers.reservationContact(supplierId)).thenReturn(Optional.empty());

        listener.on(rideCancelled(supplierId, true));

        verify(sender, never()).send(any());
    }

    /** A brand the layout can dress a mail in — the company page is not what this test is about. */
    private static ContentGateway brandStub() {
        ContentGateway content = mock(ContentGateway.class);
        when(content.brand(any())).thenReturn(new ContentGateway.Brand("not just tours", "Not Just Tours GmbH",
                "Unforgettable experiences.", Optional.empty(), "support@notjusttours.test", "+49 1"));
        return content;
    }

    @Test
    void theConfirmationCarriesTheVoucherInTheSameLanguageAsTheMail() {
        when(users.findRecipient(OWNER)).thenReturn(Optional.of(new IamGateway.Recipient("ada@example.com", "Ada")));
        when(customers.preferredLanguage(OWNER)).thenReturn(Optional.of(Language.RUSSIAN));
        when(vouchers.voucher("BKG-MAIL1", OWNER, Language.RUSSIAN)).thenReturn(Optional.of(
                new EmailAttachment("voucher-BKG-MAIL1.pdf", "application/pdf", "%PDF-1.7".getBytes())));

        listener.on(bookingCreated());

        ArgumentCaptor<EmailMessage> sent = ArgumentCaptor.forClass(EmailMessage.class);
        verify(sender).send(sent.capture());
        assertThat(sent.getValue().attachments()).singleElement()
                .satisfies(a -> {
                    assertThat(a.filename()).isEqualTo("voucher-BKG-MAIL1.pdf");
                    assertThat(a.contentType()).isEqualTo("application/pdf");
                });
        // The mail and the document must never be in different languages — one resolution, passed to both.
        verify(vouchers).voucher("BKG-MAIL1", OWNER, Language.RUSSIAN);
    }

    @Test
    void aVoucherThatCannotBeRenderedStillSendsTheConfirmation() {
        when(users.findRecipient(OWNER)).thenReturn(Optional.of(new IamGateway.Recipient("ada@example.com", "Ada")));
        when(customers.preferredLanguage(OWNER)).thenReturn(Optional.empty());
        when(vouchers.voucher(any(), any(), any())).thenReturn(Optional.empty());

        listener.on(bookingCreated());

        ArgumentCaptor<EmailMessage> sent = ArgumentCaptor.forClass(EmailMessage.class);
        verify(sender).send(sent.capture());
        // The reference is what the customer actually needs; the document is the nice-to-have. A render failure
        // must never be the reason somebody is not told their booking exists.
        assertThat(sent.getValue().attachments()).isEmpty();
        assertThat(sent.getValue().body()).contains("BKG-MAIL1");
    }

}
