package com.example.demo.markup;

import com.example.demo.supplier.ServiceType;
import java.util.UUID;

/**
 * Admin list criteria for markups: the {@code history} switch (full audit history vs. the active set),
 * optional scope filters, and paging (page clamped to ≥0, size ≤ 0 ⇒ 20, capped at 100 by the reader).
 * The active set sorts most-specific scope first; history sorts newest first. Paging exists because the
 * deactivate-and-insert design makes the history grow monotonically (CC-3).
 */
public record MarkupSearch(
        boolean history,
        ServiceType serviceType,
        UUID supplierId,
        int page,
        int size) {}
