package com.example.demo.supplier.internal.domain.supplier;

import java.util.Optional;
import java.util.UUID;

/**
 * Domain repository (port) for the {@link Supplier} aggregate. Framework-agnostic; an adapter under
 * {@code internal/infrastructure} implements it over Spring Data JPA.
 */
public interface SupplierRepository {

    Supplier save(Supplier supplier);

    Optional<Supplier> findById(UUID id);

    boolean existsBySlug(String slug);
}
