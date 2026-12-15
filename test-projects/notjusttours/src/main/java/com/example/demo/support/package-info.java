/**
 * Support — a customer↔admin support chat backed by an internal ticket model. The customer sees a single chat
 * surface ({@code /api/customer/support}) and never the word "ticket"; staff get a full inbox
 * ({@code /api/admin/support}). Under the hood every conversation is a {@code SupportTicket} header aggregate with a
 * chronological thread of messages — customer messages, admin replies, and admin-only private notes — each with up
 * to three image/PDF attachments (stored via the {@code media} module). Admins reply, add notes, close, start a chat,
 * and edit ticket metadata (priority, category, subject, booking link, assignment, waiting-state), the edits recorded
 * in a per-ticket audit log.
 *
 * <p>Invariants: exactly one open ticket per customer (a partial unique index + a locked lookup), and closure is
 * terminal (a post after close opens a fresh ticket). The customer's contact is denormalized onto the ticket at
 * creation so the inbox and notifications need no user-directory lookup.
 *
 * <p>The <strong>only</strong> public API is {@link com.example.demo.support.SupportEvent} — the domain events the
 * {@code notification} module listens to (email the customer on a reply, alert staff on a new ticket). Everything
 * else (use cases, queries, web, persistence) is internal. Support depends on {@code media}, {@code security} and
 * {@code shared} only; a booking link is a plain string (no dependency on {@code booking}).
 */
package com.example.demo.support;
