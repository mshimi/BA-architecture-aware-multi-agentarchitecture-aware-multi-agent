package com.example.demo.promocode.internal.infrastructure;

import com.example.demo.promocode.internal.domain.Partner;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Spring Data backing store for {@link Partner} — used only by its adapter. */
interface PartnerJpaRepository extends JpaRepository<Partner, UUID> {

    List<Partner> findByAgencyId(UUID agencyId);

    List<Partner> findByType(Partner.PartnerType type);
}
