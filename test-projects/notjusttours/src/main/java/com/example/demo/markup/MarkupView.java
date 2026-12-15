package com.example.demo.markup;

import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.supplier.ServiceType;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * One markup row resolved for display in the admin UI — a flat, fully-derived shape that never exposes the
 * domain entity. Scope pointers are null when unset; {@link #scope()} is the derived classification (for the
 * human label). Part of the {@code markup} module's public API.
 *
 * <p>The read side enriches display names where the source modules can answer, each batched over the page so a
 * list costs one extra query and not one per row: {@code supplierName} from the supplier module,
 * {@code serviceName} — the excursion's per-language title — from catalog's {@code ExcursionTitleQueries}, and
 * {@code createdByAdminName} / {@code deactivatedByAdminName} from iam's {@code UserDirectory}. All are null
 * when the id no longer resolves (a purged account, a deleted excursion), and the UI falls back to the id.
 *
 * <p>{@code serviceName} is filled only where {@code serviceId} points at an excursion, which today is every
 * case — a service-scoped rule is only creatable for {@code EXCURSIONS}. It stays {@link Translated} rather than
 * one resolved string: the language is the display layer's choice, as everywhere else a title crosses the wire.
 *
 * <p>{@code validFrom} / {@code validUntil} bound when the rule applies (half-open, either side null =
 * unbounded); the resolver skips rows outside their window.
 */
public record MarkupView(
        UUID id,
        MarkupScope scope,
        ServiceType serviceType,
        UUID serviceId,
        Translated<String> serviceName,
        UUID supplierId,
        String supplierName,
        BigDecimal percentage,
        String note,
        boolean active,
        Instant validFrom,
        Instant validUntil,
        Instant createdAt,
        UUID createdByAdminId,
        String createdByAdminName,
        Instant deactivatedAt,
        UUID deactivatedByAdminId,
        String deactivatedByAdminName) {}
