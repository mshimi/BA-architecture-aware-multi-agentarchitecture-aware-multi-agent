package com.example.demo.excursionref.internal.infrastructure;

import com.example.demo.excursionref.internal.domain.tag.Tag;
import com.example.demo.excursionref.internal.domain.tag.TagRepository;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;

/** Persistence adapter implementing {@link TagRepository} over {@link TagJpaRepository}. */
@Repository
class TagRepositoryAdapter implements TagRepository {

    private final TagJpaRepository jpa;

    TagRepositoryAdapter(TagJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public Tag save(Tag tag) {
        return jpa.save(tag);
    }

    @Override
    public Optional<Tag> findById(UUID id) {
        return jpa.findById(id);
    }

    @Override
    public boolean existsBySlug(String slug) {
        return jpa.existsBySlug(slug);
    }
}
