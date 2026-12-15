package com.example.demo.credit.internal.application;

import com.example.demo.credit.internal.domain.GrantSource;
import com.example.demo.shared.domain.money.Money;
import java.util.UUID;

/**
 * Putting money onto a customer's account — the one way a lot is ever born.
 *
 * <p>Its caller is the admin surface, where a person grants goodwill. Refunds do <strong>not</strong> come
 * through here: {@link RefundOwedMoney} owns them, because money coming back has to go onto the lots it came
 * from, and only it knows which those were.
 */
public interface GrantCredit {

    /**
     * Grant {@code amount} to {@code customerId}, opening their account if they have none.
     *
     * <p><strong>Idempotent on {@code idempotencyKey}.</strong> Not a nicety: this is driven by events, and
     * Spring Modulith redelivers until a handler completes. Without the key a retried delivery would grant the
     * same refund a second time, and nothing downstream would notice.
     */
    void grant(UUID customerId, Money amount, GrantSource source, String bookingReference,
            String idempotencyKey, UUID grantedBy, String reason);
}
