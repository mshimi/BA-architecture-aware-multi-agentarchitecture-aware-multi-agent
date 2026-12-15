package com.example.demo.content.internal.infrastructure;

import com.example.demo.content.internal.domain.PageContent;
import com.example.demo.content.internal.domain.PageContentRepository;
import java.util.Optional;
import org.springframework.stereotype.Repository;

/** {@link PageContentRepository} over Spring Data JPA. */
@Repository
class PageContentRepositoryAdapter implements PageContentRepository {

    private final PageContentJpaRepository jpa;

    PageContentRepositoryAdapter(PageContentJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public Optional<PageContent> findByKey(String pageKey) {
        return jpa.findById(pageKey);
    }

    @Override
    public PageContent save(PageContent page) {
        return jpa.save(page);
    }

    @Override
    public void deleteByKey(String pageKey) {
        jpa.deleteById(pageKey);
    }
}
