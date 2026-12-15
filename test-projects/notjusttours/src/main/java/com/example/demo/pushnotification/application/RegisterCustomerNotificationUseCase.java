package com.example.demo.pushnotification.application;

import com.example.demo.pushnotification.domain.CustomerNotification;
import com.example.demo.pushnotification.domain.CustomerNotificationFactory;
import com.example.demo.pushnotification.domain.CustomerNotificationRepository;
import com.example.demo.pushnotification.domain.NotificationType;
import com.example.demo.shared.annotations.UseCase;
import java.time.LocalDateTime;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Registers a {@link CustomerNotification} for a customer — one {@link Command} variant per {@link NotificationType},
 * each carrying that kind's inputs. The exhaustive {@code switch} builds the aggregate through
 * {@link CustomerNotificationFactory} (which pairs the type with its {@link com.example.demo.pushnotification.domain.Payload}),
 * then persists it. Returns the stored notification's id.
 */
@UseCase
public class RegisterCustomerNotificationUseCase {

    private final CustomerNotificationRepository notifications;

    RegisterCustomerNotificationUseCase(CustomerNotificationRepository notifications) {
        this.notifications = notifications;
    }

    @Transactional
    public UUID execute(Command command) {
        CustomerNotification notification = switch (command) {
            case SupportReply c ->
                CustomerNotificationFactory.supportReply(c.recipientId(), c.customerEmail(), c.ticketId(), c.excerpt());
            case SupportClosed c ->
                CustomerNotificationFactory.supportClosed(c.recipientId(), c.customerEmail(), c.ticketId());
            case PickupInfo c ->
                CustomerNotificationFactory.pickupInfo(c.recipientId(), c.customerEmail(), c.bookingReference(),
                        c.pickupAt(), c.pickupPoint());
            case BookingUpdate c ->
                CustomerNotificationFactory.bookingUpdate(c.recipientId(), c.customerEmail(), c.bookingReference(),
                        c.change());
            case Promotion c ->
                CustomerNotificationFactory.promotion(c.recipientId(), c.customerEmail(), c.headline(), c.promoCode());
            case General c ->
                CustomerNotificationFactory.general(c.recipientId(), c.customerEmail(), c.title(), c.message());
        };
        return notifications.save(notification).id();
    }

    /**
     * What to register — one variant per {@link NotificationType}; every variant names the recipient customer and
     * their {@code customerEmail} ({@code null} when not known).
     */
    public sealed interface Command permits SupportReply, SupportClosed, PickupInfo, BookingUpdate, Promotion, General {

        UUID recipientId();

        String customerEmail();
    }

    /** {@link NotificationType#SUPPORT_REPLY}. */
    public record SupportReply(UUID recipientId, String customerEmail, UUID ticketId, String excerpt)
            implements Command {
    }

    /** {@link NotificationType#SUPPORT_CLOSED}. */
    public record SupportClosed(UUID recipientId, String customerEmail, UUID ticketId) implements Command {
    }

    /** {@link NotificationType#PICKUP_INFO}. */
    public record PickupInfo(UUID recipientId, String customerEmail, String bookingReference, LocalDateTime pickupAt,
            String pickupPoint) implements Command {
    }

    /** {@link NotificationType#BOOKING_UPDATE}. */
    public record BookingUpdate(UUID recipientId, String customerEmail, String bookingReference, String change)
            implements Command {
    }

    /** {@link NotificationType#PROMOTION}. */
    public record Promotion(UUID recipientId, String customerEmail, String headline, String promoCode)
            implements Command {
    }

    /** {@link NotificationType#GENERAL}. */
    public record General(UUID recipientId, String customerEmail, String title, String message) implements Command {
    }
}
