package com.example.demo.content.internal.infrastructure;

import com.example.demo.content.internal.domain.faq.Faq;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/** Spring Data store for {@link Faq} — package-private. */
interface FaqJpaRepository extends JpaRepository<Faq, UUID> {

    List<Faq> findAllByOrderBySortOrderAscIdAsc();

    List<Faq> findByActiveTrueOrderBySortOrderAscIdAsc();

    @Query("select coalesce(max(f.sortOrder), 0) from Faq f")
    int maxSortOrder();
}
