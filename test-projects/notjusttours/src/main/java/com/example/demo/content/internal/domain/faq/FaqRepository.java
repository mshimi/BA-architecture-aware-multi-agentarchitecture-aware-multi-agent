package com.example.demo.content.internal.domain.faq;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Persistence port for {@link Faq}. */
public interface FaqRepository {

    /** How many FAQs exist — used by the seeder to only fill an empty table. */
    long count();

    /** All FAQs (any state), in display order — the admin view. */
    List<Faq> findAllOrdered();

    /** The <strong>active</strong> FAQs, in display order — what the storefront shows. */
    List<Faq> findActiveOrdered();

    Optional<Faq> findById(UUID id);

    /** The FAQs with these ids (order not guaranteed) — used to resolve a page section's referenced questions. */
    List<Faq> findAllById(Collection<UUID> ids);

    /** The largest {@code sortOrder} in use, or 0 when empty — to append a new FAQ at the end. */
    int maxSortOrder();

    Faq save(Faq faq);

    List<Faq> saveAll(Collection<Faq> faqs);

    void deleteById(UUID id);
}
