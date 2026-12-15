package com.example.demo.payment.internal;

import com.stripe.StripeClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Wires the instance-based {@link StripeClient} (the modern, non-static Stripe SDK entry point) from
 * {@code stripe.secret-key}. Instance-based so it can be injected and mocked in tests. A blank key doesn't break
 * startup — the client is only exercised when a payment is attempted, which then fails cleanly (mirrors the
 * OAuth-config idiom).
 *
 * <p>Explicit connect / read timeouts are set so a slow Stripe response can't hold a webhook (or the startup
 * reconciliation sweep) transaction open indefinitely and breach Stripe's own webhook-response deadline (which would
 * trigger a retry storm). Both are configurable and default to sane values.
 *
 * <p>Blank stays "payments disabled", but a <em>non-blank</em> key must look like a server-side secret key
 * ({@code sk_…} / restricted {@code rk_…}): a pasted publishable key or a typo would otherwise surface as a
 * runtime 500 during a customer's checkout — fail at boot instead.
 */
@Configuration
class StripeConfig {

    @Bean
    StripeClient stripeClient(
            @Value("${stripe.secret-key:}") String secretKey,
            @Value("${stripe.connect-timeout-ms:10000}") int connectTimeoutMs,
            @Value("${stripe.read-timeout-ms:30000}") int readTimeoutMs) {
        if (!secretKey.isBlank() && !secretKey.startsWith("sk_") && !secretKey.startsWith("rk_")) {
            throw new IllegalStateException(
                    "stripe.secret-key does not look like a server-side key (expected sk_… or rk_…) — "
                            + "a publishable key (pk_…) belongs in the frontend only");
        }
        return StripeClient.builder()
                .setApiKey(secretKey)
                .setConnectTimeout(connectTimeoutMs)
                .setReadTimeout(readTimeoutMs)

                .build();
    }
}
