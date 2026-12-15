package com.example.demo.supplier.internal.infrastructure;

import com.example.demo.supplier.internal.domain.supplier.Supplier;
import com.example.demo.supplier.internal.domain.supplier.SupplierRepository;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;

/** Persistence adapter implementing {@link SupplierRepository} over {@link SupplierJpaRepository}. */
@Repository
class SupplierRepositoryAdapter implements SupplierRepository {

    private final SupplierJpaRepository jpa;

    SupplierRepositoryAdapter(SupplierJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public Supplier save(Supplier supplier) {
        return jpa.save(supplier);
    }

    @Override
    public Optional<Supplier> findById(UUID id) {
        return jpa.findById(id);
    }

    @Override
    public boolean existsBySlug(String slug) {
        return jpa.existsBySlug(slug);
    }
}
