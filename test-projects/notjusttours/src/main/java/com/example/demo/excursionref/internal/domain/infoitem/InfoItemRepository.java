package com.example.demo.excursionref.internal.domain.infoitem;

import com.example.demo.excursionref.InfoType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Domain repository (port) for the {@link InfoItem} aggregate. */
public interface InfoItemRepository {

    InfoItem save(InfoItem item);

    Optional<InfoItem> findById(UUID id);

    /** Every item of one type, active and inactive — positions are a sequence per type. */
    List<InfoItem> findAllByType(InfoType type);

    void saveAll(Collection<InfoItem> items);

    /** The position after the type's current last one ({@code max(sortOrder) + 1}, {@code 0} when the type is empty). */
    int nextSortOrder(InfoType type);
}
