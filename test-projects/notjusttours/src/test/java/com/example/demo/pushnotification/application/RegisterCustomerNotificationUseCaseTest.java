package com.example.demo.pushnotification.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.example.demo.pushnotification.domain.BookingUpdatePayload;
import com.example.demo.pushnotification.domain.CustomerNotification;
import com.example.demo.pushnotification.domain.CustomerNotificationRepository;
import com.example.demo.pushnotification.domain.NotificationType;
import com.example.demo.pushnotification.domain.PickupInfoPayload;
import com.example.demo.pushnotification.domain.SupportReplyPayload;
import java.time.LocalDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/**
 * The register use case dispatches each per-{@link NotificationType} command to the matching type + payload. Pure
 * unit test over a mocked {@link CustomerNotificationRepository} — no Spring context or database.
 */
class RegisterCustomerNotificationUseCaseTest {

    private final CustomerNotificationRepository repository = mock(CustomerNotificationRepository.class);
    private final RegisterCustomerNotificationUseCase useCase = new RegisterCustomerNotificationUseCase(repository);

    private CustomerNotification register(RegisterCustomerNotificationUseCase.Command command) {
        when(repository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        ArgumentCaptor<CustomerNotification> saved = ArgumentCaptor.forClass(CustomerNotification.class);
        useCase.execute(command);
        org.mockito.Mockito.verify(repository).save(saved.capture());
        return saved.getValue();
    }

    @Test
    void supportReplyCommandBuildsASupportReplyNotification() {
        UUID recipient = UUID.randomUUID();
        UUID ticketId = UUID.randomUUID();

        CustomerNotification saved = register(
                new RegisterCustomerNotificationUseCase.SupportReply(recipient, "a@b.com", ticketId, "We replied"));

        assertThat(saved.recipientId()).isEqualTo(recipient);
        assertThat(saved.customerEmail()).isEqualTo("a@b.com");
        assertThat(saved.type()).isEqualTo(NotificationType.SUPPORT_REPLY);
        assertThat(saved.payload()).isInstanceOf(SupportReplyPayload.class);
        assertThat(((SupportReplyPayload) saved.payload()).ticketId()).isEqualTo(ticketId);
    }

    @Test
    void pickupInfoCommandBuildsAPickupInfoNotification() {
        LocalDateTime pickupAt = LocalDateTime.of(2026, 8, 15, 6, 30);

        CustomerNotification saved = register(new RegisterCustomerNotificationUseCase.PickupInfo(
                UUID.randomUUID(), "a@b.com", "NJT-1", pickupAt, "Hotel lobby"));

        assertThat(saved.type()).isEqualTo(NotificationType.PICKUP_INFO);
        assertThat(saved.payload()).isInstanceOf(PickupInfoPayload.class);
        assertThat(((PickupInfoPayload) saved.payload()).pickupAt()).isEqualTo(pickupAt);
    }

    @Test
    void bookingUpdateCommandBuildsABookingUpdateNotification() {
        CustomerNotification saved = register(new RegisterCustomerNotificationUseCase.BookingUpdate(
                UUID.randomUUID(), null, "NJT-2", "confirmed"));

        assertThat(saved.type()).isEqualTo(NotificationType.BOOKING_UPDATE);
        assertThat(saved.payload()).isInstanceOf(BookingUpdatePayload.class);
        assertThat(((BookingUpdatePayload) saved.payload()).change()).isEqualTo("confirmed");
    }
}
