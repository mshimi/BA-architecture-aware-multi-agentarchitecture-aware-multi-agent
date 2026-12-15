package com.example.demo.cart.internal.order.infrastructure;

import com.example.demo.cart.internal.order.domain.Order;
import com.example.demo.cart.internal.order.domain.OrderRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;

/** {@link OrderRepository} over Spring Data JPA. */
@Repository
class OrderRepositoryAdapter implements OrderRepository {

    private final OrderJpaRepository jpa;
    private final java.time.Clock clock;

    OrderRepositoryAdapter(OrderJpaRepository jpa, java.time.Clock clock) {
        this.clock = clock;
        this.jpa = jpa;
    }

    @Override
    public Order save(Order order) {
        return jpa.save(order);
    }

    @Override
    public Order saveAndFlush(Order order) {
        return jpa.saveAndFlush(order);
    }

    @Override
    public Optional<Order> findById(UUID id) {
        return jpa.findById(id);
    }

    @Override
    public Optional<Order> findByIdAndOwner(UUID id, UUID ownerId) {
        return jpa.findByIdAndOwnerId(id, ownerId);
    }

    @Override
    public Optional<Order> findDetailByIdAndOwner(UUID id, UUID ownerId) {
        return jpa.findDetailByIdAndOwnerId(id, ownerId);
    }

    @Override
    public Optional<Order> findByReferenceAndOwner(String reference, UUID ownerId) {
        return jpa.findByReferenceAndOwnerId(reference, ownerId);
    }

    @Override
    public boolean existsByReference(String reference) {
        return jpa.existsByReference(reference);
    }

    @Override
    public List<Order> findActiveHoldingAnyOf(UUID ownerId, List<UUID> itemIds) {
        return itemIds.isEmpty() ? List.of() : jpa.findActiveHoldingAnyOf(ownerId, itemIds);
    }

    @Override
    public List<Order> findByOwnerNewestFirst(UUID ownerId) {
        return jpa.findByOwnerIdOrderByCreatedAtDesc(ownerId);
    }

    @Override
    public List<Order> findExpired() {
        return jpa.findExpired(clock.instant());
    }

    @Override
    public List<Order> findStranded() {
        return jpa.findStranded();
    }

    @Override
    public List<Order> findDeadlineApproaching(Instant threshold) {
        return jpa.findDeadlineApproaching(clock.instant(), threshold);
    }

    @Override
    public List<Order> findBookingRequests() {
        return jpa.findBookingRequests();
    }
}
