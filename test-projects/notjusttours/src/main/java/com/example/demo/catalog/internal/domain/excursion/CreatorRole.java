package com.example.demo.catalog.internal.domain.excursion;

/**
 * Who created an excursion — an admin (back office) or the owning supplier (partner portal). Recorded once
 * at creation as part of the aggregate's audit, alongside {@code createdBy} / {@code createdAt}.
 */
public enum CreatorRole {

    ADMIN("Admin"),
    SUPPLIER("Supplier");

    private final String displayName;

    CreatorRole(String displayName) {
        this.displayName = displayName;
    }

    public String displayName() {
        return displayName;
    }
}
