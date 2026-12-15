package com.example.demo.credit.internal.infrastructure;

import com.example.demo.credit.internal.domain.CreditMovement;
import com.example.demo.credit.internal.domain.CustomerCreditAccount;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** The append-only movement log. Writes only ever insert; nothing here updates or deletes. */
interface MovementJpa extends JpaRepository<CreditMovement, UUID> {

    @Query("select m from CreditMovement m where m.claimId = :claimId and m.kind = "
            + "com.example.demo.credit.internal.domain.MovementKind.HOLD "
            + "and not exists (select 1 from CreditMovement r where r.claimId = :claimId and r.lotId = m.lotId "
            + "and r.kind in (com.example.demo.credit.internal.domain.MovementKind.RELEASE, "
            + "com.example.demo.credit.internal.domain.MovementKind.SPEND))")
    List<CreditMovement> standingHoldFor(@Param("claimId") UUID claimId);

    @Query("select m from CreditMovement m where m.claimId = :claimId and m.kind = "
            + "com.example.demo.credit.internal.domain.MovementKind.SPEND")
    List<CreditMovement> spendFor(@Param("claimId") UUID claimId);

    @Query("select m from CreditMovement m where m.claimId = :claimId and m.kind = "
            + "com.example.demo.credit.internal.domain.MovementKind.RELEASE")
    List<CreditMovement> releasedFor(@Param("claimId") UUID claimId);

    @Query("select m from CreditMovement m where m.claimId = :claimId and m.kind = "
            + "com.example.demo.credit.internal.domain.MovementKind.REVERSAL")
    List<CreditMovement> reversalsFor(@Param("claimId") UUID claimId);

    List<CreditMovement> findByLotIdOrderByOccurredAtAsc(UUID lotId);

    List<CreditMovement> findByAccountIdOrderByOccurredAtDesc(UUID accountId, Pageable page);

    boolean existsByIdempotencyKey(String idempotencyKey);

    boolean existsByIdempotencyKeyStartingWith(String prefix);
}
