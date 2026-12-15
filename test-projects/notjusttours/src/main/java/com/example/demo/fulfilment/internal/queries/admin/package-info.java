/**
 * The office's read side — the searchable bookings list, the trips/rides day boards, and the one-booking
 * detail with everything on it. The opposite deal from {@code ..queries.customer}: nothing is masked
 * (cost side, supplier conversation, no-show records, notes, provenance), and nothing is decided — the
 * write side's gates surface as facts for the screens to render, never re-derived.
 *
 * <p>Supplier names resolve at read time through the module's supplier gateway, one query per screen.
 * The customer's name deliberately does not: the admin frontend joins {@code /api/admin/customers/{id}}
 * off {@code ownerId}, so this module never reaches into another's read model for display data it does
 * not own.
 */
package com.example.demo.fulfilment.internal.queries.admin;
