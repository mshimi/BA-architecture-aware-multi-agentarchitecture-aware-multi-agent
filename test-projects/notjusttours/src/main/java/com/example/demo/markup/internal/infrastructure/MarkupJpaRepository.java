package com.example.demo.markup.internal.infrastructure;

import com.example.demo.markup.internal.domain.Markup;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Spring Data JPA repository over the {@code markups} table. Package-private — reached via the adapter. */
interface MarkupJpaRepository extends JpaRepository<Markup, UUID> {

    List<Markup> findByActiveTrue();

    List<Markup> findAllByOrderByCreatedAtDesc();
}
