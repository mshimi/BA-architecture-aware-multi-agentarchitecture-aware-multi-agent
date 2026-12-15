package com.example.demo.content.internal.infrastructure;

import com.example.demo.content.internal.domain.faq.Faq;
import com.example.demo.content.internal.domain.faq.FaqRepository;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;

/** {@link FaqRepository} over Spring Data JPA. */
@Repository
class FaqRepositoryAdapter implements FaqRepository {

    private final FaqJpaRepository jpa;

    FaqRepositoryAdapter(FaqJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public long count() {
        return jpa.count();
    }

    @Override
    public List<Faq> findAllOrdered() {
        return jpa.findAllByOrderBySortOrderAscIdAsc();
    }

    @Override
    public List<Faq> findActiveOrdered() {
        return jpa.findByActiveTrueOrderBySortOrderAscIdAsc();
    }

    @Override
    public Optional<Faq> findById(UUID id) {
        return jpa.findById(id);
    }

    @Override
    public List<Faq> findAllById(Collection<UUID> ids) {
        return jpa.findAllById(ids);
    }

    @Override
    public int maxSortOrder() {
        return jpa.maxSortOrder();
    }

    @Override
    public Faq save(Faq faq) {
        return jpa.save(faq);
    }

    @Override
    public List<Faq> saveAll(Collection<Faq> faqs) {
        return jpa.saveAll(faqs);
    }

    @Override
    public void deleteById(UUID id) {
        jpa.deleteById(id);
    }
}
