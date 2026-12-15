package com.example.demo.pushnotification.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.demo.pushnotification.domain.CustomerNotification;
import com.example.demo.pushnotification.domain.CustomerNotificationRepository;
import com.example.demo.pushnotification.domain.GeneralPayload;
import com.example.demo.pushnotification.domain.NotificationType;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Marking read is ownership-scoped (a foreign or unknown id reports "not found" and writes nothing), idempotent on the
 * first read time, and "mark all" delegates the bounded set-based flip. Pure unit test over a mock repo.
 */
class MarkCustomerNotificationReadUseCaseTest {

    private final CustomerNotificationRepository repository = mock(CustomerNotificationRepository.class);
    private final MarkCustomerNotificationReadUseCase useCase = new MarkCustomerNotificationReadUseCase(repository);

    private final UUID recipient = UUID.randomUUID();

    private CustomerNotification notificationFor(UUID recipientId) {
        return CustomerNotification.create(recipientId, null, NotificationType.GENERAL,
                new GeneralPayload("title", "message"));
    }

    @Test
    void marksOwnNotificationReadAndSaves() {
        CustomerNotification notification = notificationFor(recipient);
        when(repository.findById(notification.id())).thenReturn(Optional.of(notification));

        boolean marked = useCase.markRead(recipient, notification.id());

        assertThat(marked).isTrue();
        assertThat(notification.isRead()).isTrue();
        verify(repository).save(notification);
    }

    @Test
    void reMarkingKeepsTheFirstReadTime() {
        CustomerNotification notification = notificationFor(recipient);
        when(repository.findById(notification.id())).thenReturn(Optional.of(notification));

        useCase.markRead(recipient, notification.id());
        Instant firstReadAt = notification.readAt();
        useCase.markRead(recipient, notification.id());

        assertThat(notification.readAt()).isEqualTo(firstReadAt);
    }

    @Test
    void refusesAForeignNotificationWithoutWriting() {
        CustomerNotification foreign = notificationFor(UUID.randomUUID());
        when(repository.findById(foreign.id())).thenReturn(Optional.of(foreign));

        boolean marked = useCase.markRead(recipient, foreign.id());

        assertThat(marked).isFalse();
        assertThat(foreign.isRead()).isFalse();
        verify(repository, never()).save(any());
    }

    @Test
    void reportsAnUnknownIdAsNotFound() {
        UUID unknown = UUID.randomUUID();
        when(repository.findById(unknown)).thenReturn(Optional.empty());

        assertThat(useCase.markRead(recipient, unknown)).isFalse();
        verify(repository, never()).save(any());
    }

    @Test
    void markAllDelegatesTheBoundedSetBasedFlip() {
        when(repository.markAllRead(eq(recipient), any(Instant.class), anyInt())).thenReturn(7);

        assertThat(useCase.markAllRead(recipient)).isEqualTo(7);

        verify(repository).markAllRead(eq(recipient), any(Instant.class), eq(500));
    }
}
