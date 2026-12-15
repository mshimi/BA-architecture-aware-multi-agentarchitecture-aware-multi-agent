package com.example.demo.getyourguide.internal.domain.product;

/** Local product lifecycle; ENABLED does not assert remote publication. */
public enum ProductState {
    DRAFT,
    ENABLED,
    DISABLED,
    ARCHIVED
}

