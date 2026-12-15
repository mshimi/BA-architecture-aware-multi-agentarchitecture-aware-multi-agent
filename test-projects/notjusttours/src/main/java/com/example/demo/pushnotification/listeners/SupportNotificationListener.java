package com.example.demo.pushnotification.listeners;

import com.example.demo.pushnotification.application.RegisterCustomerNotificationUseCase;
import com.example.demo.support.SupportEvent;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * Registers a customer notification from support activity, so it lands in the customer's notification centre and is
 * pushed live to their stream. Reacts to support's public events: {@link SupportEvent.AdminReplied} (an admin reply,
 * or the first message of an admin-started ticket — a private note raises nothing) and {@link SupportEvent.TicketClosed}
 * (the conversation was closed, so the customer's chat refreshes to its closed state).
 * {@code @ApplicationModuleListener} — async, own transaction, after commit.
 */
@Component
class SupportNotificationListener {

    private final RegisterCustomerNotificationUseCase register;

    SupportNotificationListener(RegisterCustomerNotificationUseCase register) {
        this.register = register;
    }

    @ApplicationModuleListener
    void on(SupportEvent.AdminReplied event) {
        register.execute(new RegisterCustomerNotificationUseCase.SupportReply(
                event.userId(), event.customerEmail(), event.ticketId(), event.excerpt()));
    }

    @ApplicationModuleListener
    void on(SupportEvent.TicketClosed event) {
        // TicketClosed carries no email (only the customer's user id) — the in-app + SSE notification still reach them.
        register.execute(new RegisterCustomerNotificationUseCase.SupportClosed(
                event.userId(), null, event.ticketId()));
    }
}
