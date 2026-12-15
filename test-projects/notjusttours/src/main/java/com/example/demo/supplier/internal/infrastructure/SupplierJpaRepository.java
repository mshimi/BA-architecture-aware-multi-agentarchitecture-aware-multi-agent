package com.example.demo.supplier.internal.infrastructure;

import com.example.demo.supplier.internal.domain.supplier.Supplier;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Spring Data repository for {@link Supplier}. Package-private — used only by the adapter. */
interface SupplierJpaRepository extends JpaRepository<Supplier, UUID> {

    boolean existsBySlug(String slug);
}
