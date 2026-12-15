package com.example.demo.transferref.internal.queries;

import com.example.demo.transferref.TransferExtraView;
import com.example.demo.transferref.internal.domain.transferextra.TransferExtra;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/**
 * Read-only projection of {@link TransferExtra} into {@link TransferExtraView} (CQRS read side). Loads the full
 * list; the translated-title filter / sort and paging are derived in memory by the queries handler (extras are a
 * small reference set). Package-private — used only by the queries handler.
 */
interface TransferExtraReadRepository extends Repository<TransferExtra, UUID> {

    String SELECT = "select new com.example.demo.transferref.TransferExtraView("
            + "e.id, e.content.title, e.content.description, "
            + "e.dimensions.length, e.dimensions.width, e.dimensions.height, e.paxValue, e.active) "
            + "from TransferExtra e ";

    // No order-by: the handler always re-sorts in memory by the requested sort key (F6).
    @Query(SELECT)
    List<TransferExtraView> findAllViews();

    @Query(SELECT + "where e.id = :id")
    Optional<TransferExtraView> findViewById(@Param("id") UUID id);
}
