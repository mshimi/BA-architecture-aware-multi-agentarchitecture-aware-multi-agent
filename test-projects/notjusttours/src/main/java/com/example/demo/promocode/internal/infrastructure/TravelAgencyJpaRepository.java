package com.example.demo.promocode.internal.infrastructure;

import com.example.demo.promocode.internal.domain.TravelAgency;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Spring Data backing store for {@link TravelAgency} — used only by its adapter. */
interface TravelAgencyJpaRepository extends JpaRepository<TravelAgency, UUID> {
}
