package com.example.demo.transferref.internal.infrastructure;

import com.example.demo.transferref.internal.domain.transferextra.TransferExtra;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Spring Data repository for {@link TransferExtra}. Package-private — used only by the adapter.
 *
 * <p>The duplicate probes are native: the title is a jsonb map keyed by {@code Language} enum names, so the
 * English text is {@code title->>'ENGLISH'} — not expressible in JPQL (F2).
 */
interface TransferExtraJpaRepository extends JpaRepository<TransferExtra, UUID> {

    @Query(value = "select exists(select 1 from transfer_extras "
            + "where lower(title->>'ENGLISH') = lower(:title))", nativeQuery = true)
    boolean existsByEnglishTitle(@Param("title") String title);

    @Query(value = "select exists(select 1 from transfer_extras "
            + "where lower(title->>'ENGLISH') = lower(:title) and id <> :id)", nativeQuery = true)
    boolean existsByEnglishTitleExcluding(@Param("title") String title, @Param("id") UUID id);
}
