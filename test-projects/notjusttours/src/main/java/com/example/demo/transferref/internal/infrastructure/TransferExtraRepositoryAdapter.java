package com.example.demo.transferref.internal.infrastructure;

import com.example.demo.transferref.internal.domain.transferextra.TransferExtra;
import com.example.demo.transferref.internal.domain.transferextra.TransferExtraRepository;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;

/** Persistence adapter implementing {@link TransferExtraRepository} over {@link TransferExtraJpaRepository}. */
@Repository
class TransferExtraRepositoryAdapter implements TransferExtraRepository {

    private final TransferExtraJpaRepository jpa;

    TransferExtraRepositoryAdapter(TransferExtraJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public TransferExtra save(TransferExtra transferExtra) {
        return jpa.save(transferExtra);
    }

    @Override
    public Optional<TransferExtra> findById(UUID id) {
        return jpa.findById(id);
    }

    @Override
    public boolean existsByEnglishTitle(String englishTitle) {
        return jpa.existsByEnglishTitle(englishTitle);
    }

    @Override
    public boolean existsByEnglishTitleExcluding(String englishTitle, UUID excludeId) {
        return jpa.existsByEnglishTitleExcluding(englishTitle, excludeId);
    }
}
