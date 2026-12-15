/**
 * The {@code markup} module: admin-authored percentage markups, scoped by
 * {@code (serviceType, serviceId, supplierId)} and resolved via a specificity ladder to turn a supplier
 * NET cost into the customer selling price. Ported from the Go {@code notjusttours} markup bounded context.
 *
 * <p>Rows are immutable — an "edit" is a deactivate + insert, so the history accumulates and at most one
 * active row occupies any one scope. When no active row covers a request the resolver returns a synthetic
 * {@link com.example.demo.markup.MarkupProvider#DEFAULT_PERCENTAGE} (never persisted).
 *
 * <p>Public API (module root): the read-side {@link com.example.demo.markup.MarkupProvider} resolver port
 * other modules (catalog pricing) depend on — the markup analogue of the currency conversion port — plus the
 * admin write {@link com.example.demo.markup.MarkupUseCase}, the read {@link com.example.demo.markup.MarkupQueries},
 * the {@link com.example.demo.markup.MarkupScope} classification, the {@link com.example.demo.markup.MarkupView},
 * the {@link com.example.demo.markup.MarkupEvent} and the typed {@link com.example.demo.markup.MarkupException}.
 * The JPA entity, handlers and resolver implementation are hidden under {@code internal}.
 *
 * <p>Inbound SPI this module <em>consumes</em> when present:
 * {@link com.example.demo.markup.ExcursionTitleSource} — the batch id → title lookup that lets the admin list name
 * the excursion a rule targets, implemented by {@code catalog}. Declared here rather than consumed from catalog
 * because catalog already depends on this module for pricing, and the reverse import would close a cycle.
 */
package com.example.demo.markup;
