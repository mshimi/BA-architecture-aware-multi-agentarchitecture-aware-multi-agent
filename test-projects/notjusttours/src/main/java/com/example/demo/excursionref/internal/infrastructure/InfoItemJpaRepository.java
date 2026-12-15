package com.example.demo.excursionref.internal.infrastructure;

import com.example.demo.excursionref.InfoType;
import com.example.demo.excursionref.internal.domain.infoitem.InfoItem;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Spring Data repository for {@link InfoItem}. Package-private — used only by the adapter. */
interface InfoItemJpaRepository extends JpaRepository<InfoItem, UUID> {

    List<InfoItem> findByType(InfoType type);

    /** {@code max(sortOrder) + 1} within the type; {@code 0} when the type has no items yet. */
    @Query("select coalesce(max(i.sortOrder), -1) + 1 from InfoItem i where i.type = :type")
    int nextSortOrder(@Param("type") InfoType type);
}
