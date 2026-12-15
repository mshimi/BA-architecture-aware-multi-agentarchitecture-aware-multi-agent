package com.example.demo.promocode.internal.application;

import com.example.demo.promocode.internal.domain.Partner;
import com.example.demo.promocode.internal.domain.PartnerRepository;
import com.example.demo.promocode.internal.domain.PromoCodeException;
import com.example.demo.promocode.internal.domain.TravelAgency;
import com.example.demo.promocode.internal.domain.TravelAgencyRepository;
import com.example.demo.shared.annotations.UseCase;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Write side of partners — the people promo codes are attributed to: agency workers (require an active
 * {@link TravelAgency}) and street promoters. One handler behind both admin surfaces, since the entity
 * is unified ({@link Partner}).
 */
@UseCase
public class PartnerHandler {

    private final PartnerRepository partners;
    private final TravelAgencyRepository agencies;

    PartnerHandler(PartnerRepository partners, TravelAgencyRepository agencies) {
        this.partners = partners;
        this.agencies = agencies;
    }

    @Transactional
    public UUID createWorker(CreateWorker command) {
        TravelAgency agency = agencies.findById(command.agencyId())
                .orElseThrow(() -> new PromoCodeException.AgencyNotFound(command.agencyId()));
        if (!agency.isActive()) {
            throw new PromoCodeException.AgencyDeactivated(agency.id());
        }
        Partner worker = Partner.worker(agency.id(), command.name(), command.phone(), command.note(),
                command.adminId());
        return partners.save(worker).id();
    }

    @Transactional
    public UUID createPromoter(CreatePromoter command) {
        Partner promoter = Partner.promoter(command.name(), command.phone(), command.note(), command.adminId());
        return partners.save(promoter).id();
    }

    @Transactional
    public void deactivate(UUID partnerId, UUID adminId) {
        Partner partner = partners.findById(partnerId)
                .orElseThrow(() -> new PromoCodeException.PartnerNotFound(partnerId));
        if (!partner.deactivate(adminId)) {
            throw new PromoCodeException.PartnerDeactivated(partnerId);
        }
        partners.save(partner);
    }

    public record CreateWorker(UUID agencyId, String name, String phone, String note, UUID adminId) {
    }

    public record CreatePromoter(String name, String phone, String note, UUID adminId) {
    }
}
