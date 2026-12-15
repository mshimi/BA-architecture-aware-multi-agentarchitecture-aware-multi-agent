package com.example.demo.excursionref.internal.domain.tag;

import java.util.Optional;
import java.util.UUID;

/** Domain repository (port) for the {@link Tag} aggregate. */
public interface TagRepository {

    Tag save(Tag tag);

    Optional<Tag> findById(UUID id);

    boolean existsBySlug(String slug);
}
