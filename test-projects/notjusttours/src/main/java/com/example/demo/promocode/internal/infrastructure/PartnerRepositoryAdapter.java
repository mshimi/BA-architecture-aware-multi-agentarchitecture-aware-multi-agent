package com.example.demo.promocode.internal.infrastructure;

import com.example.demo.promocode.internal.domain.Partner;
import com.example.demo.promocode.internal.domain.PartnerRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;

/** {@link PartnerRepository} over Spring Data JPA. */
@Repository
class PartnerRepositoryAdapter implements PartnerRepository {

    private final PartnerJpaRepository jpa;

    PartnerRepositoryAdapter(PartnerJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public Partner save(Partner partner) {
        return jpa.save(partner);
    }

    @Override
    public Optional<Partner> findById(UUID id) {
        return jpa.findById(id);
    }

    @Override
    public List<Partner> findByAgencyId(UUID agencyId) {
        return jpa.findByAgencyId(agencyId);
    }

    @Override
    public List<Partner> findByType(Partner.PartnerType type) {
        return jpa.findByType(type);
    }

    @Override
    public List<Partner> findByIds(java.util.Collection<UUID> ids) {
        return jpa.findAllById(List.copyOf(ids));
    }

    @Override
    public List<Partner> findAll() {
        return jpa.findAll();
    }
}
