/**
 * The {@code adminnotification} module: the back office's notification centre — what the staff are told,
 * served under {@code /api/admin/notifications/**} to the admin SPA.
 *
 * <p><strong>Broadcast, not addressed.</strong> One {@code AdminNotification} row is written per event and
 * every admin sees it; who has read it is a separate {@code AdminNotificationRead} receipt, and who wants to
 * see which kinds at all is an {@code AdminSubscription}. That is the shape the audience calls for: an
 * operations event concerns whoever is on shift, not a named person, so fanning one row out into a row per
 * admin would multiply storage by the size of the team and still be wrong the moment somebody is hired.
 *
 * <p><strong>Reactive, then live.</strong> Other modules' events ({@code support} tickets, {@code cart}
 * orders, {@code payment} mismatches) produce the row inside their transaction; an {@code AFTER_COMMIT}
 * listener pushes it to whichever admins have a stream open.
 *
 * <p><strong>Not the customer centre.</strong> {@code pushnotification} is a per-customer feed with its own
 * payloads and its own URL prefix. The two resemble each other closely enough to invite a shared
 * abstraction, and a shared one would have to keep explaining which audience it meant — they are kept apart
 * on purpose.
 *
 * <p>Split out of the former {@code notification} module (2026-08-05); see
 * {@code docs/adminnotification.md} for the standing review of this channel.
 */
package com.example.demo.adminnotification;
