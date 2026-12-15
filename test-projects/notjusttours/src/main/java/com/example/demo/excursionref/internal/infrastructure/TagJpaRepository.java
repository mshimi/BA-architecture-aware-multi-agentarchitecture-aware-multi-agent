package com.example.demo.excursionref.internal.infrastructure;

import com.example.demo.excursionref.internal.domain.tag.Tag;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Spring Data repository for {@link Tag}. Package-private — used only by the adapter. */
interface TagJpaRepository extends JpaRepository<Tag, UUID> {

    boolean existsBySlug(String slug);
}
