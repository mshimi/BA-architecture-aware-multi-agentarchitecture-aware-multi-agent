/**
 * The {@code pushnotification} module: the customer's notification centre — persisted
 * {@code CustomerNotification} rows plus a live per-customer stream, served under
 * {@code /api/notifications/**} to the SPA.
 *
 * <p><strong>Aggregate:</strong> {@code CustomerNotification}, one row per thing a customer is told, with a
 * sealed {@code Payload} per {@code NotificationType} — a booking update, pickup information, a support
 * reply, a promotion. The payload is stored as JSON, so a type can gain a field without a migration and an
 * old row still reads.
 *
 * <p><strong>Reactive, then live.</strong> Other modules' events produce the row inside their transaction;
 * an {@code AFTER_COMMIT} listener pushes it to any stream the customer has open. The split matters: the
 * notification is durable whether or not anybody is listening, and the push is best-effort on top of a fact
 * that is already saved.
 *
 * <p><strong>Audience:</strong> customers only, keyed by the id on their own token. The admin feed is a
 * different module ({@code adminnotification}) with a different audience, a different broadcast rule and a
 * different URL prefix — the two look alike and must not be merged into a shared abstraction that would then
 * have to explain which of them it means.
 *
 * <p>Split out of the former {@code notification} module (2026-08-05); see
 * {@code docs/pushnotification.md} for the standing review of this channel.
 */
package com.example.demo.pushnotification;
