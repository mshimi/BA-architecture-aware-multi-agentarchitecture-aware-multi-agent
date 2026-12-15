package com.example.demo.content.internal.infrastructure;

import com.example.demo.content.internal.domain.PageLocaleReadiness;
import com.example.demo.content.internal.domain.PageLocaleReadinessRepository;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Repository;

/** {@link PageLocaleReadinessRepository} over Spring Data JPA. */
@Repository
class PageLocaleReadinessRepositoryAdapter implements PageLocaleReadinessRepository {

    private final PageLocaleReadinessJpaRepository jpa;

    PageLocaleReadinessRepositoryAdapter(PageLocaleReadinessJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public Optional<PageLocaleReadiness> findByKey(String pageKey) {
        return jpa.findById(pageKey);
    }

    @Override
    public List<PageLocaleReadiness> all() {
        return jpa.findAll();
    }

    @Override
    public PageLocaleReadiness save(PageLocaleReadiness readiness) {
        return jpa.save(readiness);
    }
}
