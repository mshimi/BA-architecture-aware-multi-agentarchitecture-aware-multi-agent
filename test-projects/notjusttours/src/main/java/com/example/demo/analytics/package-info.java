/**
 * Analytics — a passive, <strong>event-only</strong> module that records storefront visitor activity for later
 * insight (which excursions get viewed, how often, by whom and on what). It owns the {@link
 * com.example.demo.analytics.AnalyticsEvent} contract (its public API); producers — the storefront — publish those
 * events, and analytics reacts and persists each as a row (e.g. {@code excursion_visits}). Ingestion is event-only
 * (no command API), so tracking never adds work to the request path; on top of the log sits an admin-only read
 * surface ({@code /api/admin/analytics/**}, ROLE_ADMIN via the global admin rule — no code dependency on security)
 * that folds the rows into reports. Dependencies flow one way: producers depend on analytics to publish; analytics
 * depends on nothing but {@code shared}.
 */
package com.example.demo.analytics;
