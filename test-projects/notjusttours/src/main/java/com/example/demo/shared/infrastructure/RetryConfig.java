package com.example.demo.shared.infrastructure;

import org.springframework.context.annotation.Configuration;
import org.springframework.retry.annotation.EnableRetry;

/**
 * Enables {@code @Retryable} weaving app-wide. Used for transient-failure retries on outbound I/O only —
 * the OAuth token exchange and the GCS media upload — always paired with client timeouts so a retry
 * multiplies a bounded wait, never an unbounded one. Deliberately <strong>not</strong> applied to Stripe
 * charge creation: without idempotency keys a retried charge is a potential double charge.
 */
@Configuration
@EnableRetry
class RetryConfig {
}
