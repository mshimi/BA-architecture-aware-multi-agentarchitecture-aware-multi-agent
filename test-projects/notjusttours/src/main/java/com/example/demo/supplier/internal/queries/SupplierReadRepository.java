package com.example.demo.supplier.internal.queries;

import com.example.demo.supplier.SupplierStatus;
import com.example.demo.supplier.internal.domain.supplier.Supplier;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

/**
 * Read-only access to {@link Supplier} state for the query side. The supplier dataset is small (admin
 * reference data), so the list is loaded whole and filtered/sorted/mapped in the handler — the aggregate's
 * embedded value objects and {@code @ElementCollection}s don't lend themselves to JPQL projection.
 *
 * <p>The collections are LAZY on the entity; every finder here fetch-joins them via {@code @EntityGraph}
 * because the handler maps {@code services()}/{@code payouts()} into the views <em>outside</em> any
 * transaction (open-in-view is off). One {@code Set} + one bag stays under Hibernate's multiple-bag limit.
 */
interface SupplierReadRepository extends Repository<Supplier, UUID> {

    /** The supplier's operational status, or empty when no supplier has that id. */
    @Query("select s.status from Supplier s where s.id = ?1")
    Optional<SupplierStatus> findStatusById(UUID id);

    @EntityGraph(attributePaths = {"services", "payouts"})
    Optional<Supplier> findById(UUID id);

    @EntityGraph(attributePaths = {"services", "payouts"})
    List<Supplier> findAll();

    /** The suppliers with these ids — for batch summaries, instead of loading the whole table. */
    @EntityGraph(attributePaths = {"services", "payouts"})
    List<Supplier> findByIdIn(java.util.Collection<UUID> ids);

    /** The validated suppliers in {@code status} — the selectable-list base set, narrowed in the database. */
    @EntityGraph(attributePaths = {"services", "payouts"})
    List<Supplier> findByStatusAndValidatedTrue(SupplierStatus status);
}
