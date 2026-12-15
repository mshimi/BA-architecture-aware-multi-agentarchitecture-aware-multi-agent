package com.example.demo.promocode.internal.infrastructure;

import com.example.demo.promocode.internal.domain.TravelAgency;
import com.example.demo.promocode.internal.domain.TravelAgencyRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;

/** {@link TravelAgencyRepository} over Spring Data JPA. */
@Repository
class TravelAgencyRepositoryAdapter implements TravelAgencyRepository {

    private final TravelAgencyJpaRepository jpa;

    TravelAgencyRepositoryAdapter(TravelAgencyJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public TravelAgency save(TravelAgency agency) {
        return jpa.save(agency);
    }

    @Override
    public Optional<TravelAgency> findById(UUID id) {
        return jpa.findById(id);
    }

    @Override
    public List<TravelAgency> findAll() {
        return jpa.findAll();
    }
}
