package com.example.demo.pushnotification.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.demo.pushnotification.domain.CustomerNotificationRepository;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** The read use case caps the recent / unread lists at 10 and delegates the count. Pure unit test over a mock repo. */
class GetCustomerNotificationsUseCaseTest {

    private final CustomerNotificationRepository repository = mock(CustomerNotificationRepository.class);
    private final GetCustomerNotificationsUseCase useCase = new GetCustomerNotificationsUseCase(repository);

    @Test
    void recentReadsTheFirstPageOfTen() {
        UUID recipient = UUID.randomUUID();
        when(repository.findForRecipient(recipient, 0, 10)).thenReturn(List.of());

        useCase.recent(recipient);

        verify(repository).findForRecipient(recipient, 0, 10);
    }

    @Test
    void unreadReadsTheFirstPageOfTenUnread() {
        UUID recipient = UUID.randomUUID();
        when(repository.findUnreadForRecipient(recipient, 0, 10)).thenReturn(List.of());

        useCase.unread(recipient);

        verify(repository).findUnreadForRecipient(recipient, 0, 10);
    }

    @Test
    void unreadCountDelegatesToTheRepository() {
        UUID recipient = UUID.randomUUID();
        when(repository.countUnread(recipient)).thenReturn(3L);

        assertThat(useCase.unreadCount(recipient)).isEqualTo(3L);
    }
}
