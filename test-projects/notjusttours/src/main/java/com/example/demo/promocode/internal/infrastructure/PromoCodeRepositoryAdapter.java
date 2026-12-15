package com.example.demo.promocode.internal.infrastructure;

import com.example.demo.promocode.internal.domain.PromoCode;
import com.example.demo.promocode.internal.domain.PromoCodeRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;

/** {@link PromoCodeRepository} over Spring Data JPA. */
@Repository
class PromoCodeRepositoryAdapter implements PromoCodeRepository {

    private final PromoCodeJpaRepository jpa;

    PromoCodeRepositoryAdapter(PromoCodeJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public PromoCode save(PromoCode code) {
        return jpa.save(code);
    }

    @Override
    public List<PromoCode> saveAll(List<PromoCode> codes) {
        return jpa.saveAll(codes);
    }

    @Override
    public Optional<PromoCode> findById(UUID id) {
        return jpa.findById(id);
    }

    @Override
    public boolean tryRedeem(UUID id) {
        return jpa.tryRedeem(id) == 1;
    }

    @Override
    public void releaseRedemption(UUID id) {
        jpa.releaseRedemption(id);
    }

    @Override
    public Optional<PromoCode> findByCode(String normalizedCode) {
        return jpa.findByCode(normalizedCode);
    }

    @Override
    public boolean existsByCode(String normalizedCode) {
        return jpa.existsByCode(normalizedCode);
    }

    @Override
    public List<PromoCode> findByPartnerId(UUID partnerId) {
        return jpa.findByPartnerId(partnerId);
    }

    @Override
    public List<PromoCode> findByBatchId(UUID batchId) {
        return jpa.findByBatchId(batchId);
    }

    @Override
    public List<PromoCode> findAllNewestFirst() {
        return jpa.findAllByOrderByCreatedAtDesc();
    }
}
