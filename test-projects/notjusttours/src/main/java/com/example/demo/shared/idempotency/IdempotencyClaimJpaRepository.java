package com.example.demo.shared.idempotency;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Spring Data half of the claims table — {@code saveAndFlush} only, so the conflict surfaces in-call. */
interface IdempotencyClaimJpaRepository extends JpaRepository<IdempotencyClaim, UUID> {
}
