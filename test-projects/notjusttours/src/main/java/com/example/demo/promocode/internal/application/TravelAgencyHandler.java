package com.example.demo.promocode.internal.application;

import com.example.demo.promocode.internal.domain.PromoCodeException;
import com.example.demo.promocode.internal.domain.TravelAgency;
import com.example.demo.promocode.internal.domain.TravelAgencyRepository;
import com.example.demo.shared.annotations.UseCase;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Write side of travel agencies — the partner organizations whose workers hand promo-code lists to
 * clients. Module-internal (the admin controllers are the only callers); commands are the nested
 * records, invariants live on the {@link TravelAgency} aggregate.
 */
@UseCase
public class TravelAgencyHandler {

    private final TravelAgencyRepository agencies;

    TravelAgencyHandler(TravelAgencyRepository agencies) {
        this.agencies = agencies;
    }

    @Transactional
    public UUID create(CreateAgency command) {
        TravelAgency agency = TravelAgency.create(command.name(), command.contactPerson(), command.phone(),
                command.email(), command.note(), command.adminId());
        return agencies.save(agency).id();
    }

    @Transactional
    public void update(UpdateAgency command) {
        TravelAgency agency = require(command.agencyId());
        if (!agency.isActive()) {
            throw new PromoCodeException.AgencyDeactivated(agency.id());
        }
        agency.update(command.name(), command.contactPerson(), command.phone(), command.email(), command.note());
        agencies.save(agency);
    }

    @Transactional
    public void deactivate(UUID agencyId, UUID adminId) {
        TravelAgency agency = require(agencyId);
        if (!agency.deactivate(adminId)) {
            throw new PromoCodeException.AgencyDeactivated(agencyId);
        }
        agencies.save(agency);
    }

    private TravelAgency require(UUID agencyId) {
        return agencies.findById(agencyId)
                .orElseThrow(() -> new PromoCodeException.AgencyNotFound(agencyId));
    }

    public record CreateAgency(String name, String contactPerson, String phone, String email, String note,
            UUID adminId) {
    }

    public record UpdateAgency(UUID agencyId, String name, String contactPerson, String phone, String email,
            String note) {
    }
}
