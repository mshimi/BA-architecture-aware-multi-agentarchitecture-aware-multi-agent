package com.example.demo.excursionref.internal.infrastructure;

import com.example.demo.excursionref.InfoType;
import com.example.demo.excursionref.internal.domain.infoitem.InfoItem;
import com.example.demo.excursionref.internal.domain.infoitem.InfoItemRepository;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;

/** Persistence adapter implementing {@link InfoItemRepository} over {@link InfoItemJpaRepository}. */
@Repository
class InfoItemRepositoryAdapter implements InfoItemRepository {

    private final InfoItemJpaRepository jpa;

    InfoItemRepositoryAdapter(InfoItemJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public InfoItem save(InfoItem item) {
        return jpa.save(item);
    }

    @Override
    public Optional<InfoItem> findById(UUID id) {
        return jpa.findById(id);
    }

    @Override
    public List<InfoItem> findAllByType(InfoType type) {
        return jpa.findByType(type);
    }

    @Override
    public void saveAll(Collection<InfoItem> items) {
        jpa.saveAll(items);
    }

    @Override
    public int nextSortOrder(InfoType type) {
        return jpa.nextSortOrder(type);
    }
}
