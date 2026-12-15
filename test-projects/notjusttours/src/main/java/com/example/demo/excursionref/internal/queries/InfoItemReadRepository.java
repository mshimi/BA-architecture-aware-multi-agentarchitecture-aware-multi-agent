package com.example.demo.excursionref.internal.queries;

import com.example.demo.excursionref.InfoItemView;
import com.example.demo.excursionref.internal.domain.infoitem.InfoItem;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

/**
 * Read-only projection of {@link InfoItem} into {@link InfoItemView.Detail} (CQRS read side). Loads the full
 * ordered list; active / by-id / by-type / search are derived in memory (cached via {@code ExcursionRefDetailCache}).
 */
interface InfoItemReadRepository extends Repository<InfoItem, UUID> {

    String SELECT = "select new com.example.demo.excursionref.InfoItemView$Detail("
            + "i.id, i.type, i.active, i.sortOrder, i.text) from InfoItem i ";

    @Query(SELECT + "order by i.type, i.sortOrder")
    List<InfoItemView.Detail> findAllDetails();
}
