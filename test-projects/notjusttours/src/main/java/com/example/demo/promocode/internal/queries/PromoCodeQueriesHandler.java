package com.example.demo.promocode.internal.queries;

import com.example.demo.promocode.internal.domain.Partner;
import com.example.demo.promocode.internal.domain.PartnerRepository;
import com.example.demo.promocode.internal.domain.PromoCode;
import com.example.demo.promocode.internal.domain.PromoCodeException;
import com.example.demo.promocode.internal.domain.PromoCodeRepository;
import com.example.demo.promocode.internal.domain.TravelAgency;
import com.example.demo.promocode.internal.domain.TravelAgencyRepository;
import com.example.demo.shared.Page;
import com.example.demo.shared.annotations.Queries;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.transaction.annotation.Transactional;
import com.example.demo.shared.web.PageClamp;

/**
 * Read side of the promocode module — the admin views. Agencies and partners are small reference sets,
 * loaded whole and filtered in memory (the {@code SupplierReadRepository} rationale); codes use the
 * derived finders per partner / batch and paginate the full listing in memory (a marketing dataset,
 * thousands at most). Attribution names ({@code partnerName} / {@code agencyName}) are resolved in one
 * batch per call — no N+1.
 */
@Queries
public class PromoCodeQueriesHandler {

    private final TravelAgencyRepository agencies;
    private final PartnerRepository partners;
    private final PromoCodeRepository promoCodes;

    PromoCodeQueriesHandler(TravelAgencyRepository agencies, PartnerRepository partners,
            PromoCodeRepository promoCodes) {
        this.agencies = agencies;
        this.partners = partners;
        this.promoCodes = promoCodes;
    }

    /** All agencies (optionally only (in)active ones), newest first, each with its worker head-count. */
    @Transactional(readOnly = true)
    public List<TravelAgencyView> listAgencies(Boolean active) {
        Map<UUID, Long> workerCounts = partners.findByType(Partner.PartnerType.AGENCY_WORKER).stream()
                .collect(Collectors.groupingBy(Partner::agencyId, Collectors.counting()));
        return agencies.findAll().stream()
                .filter(agency -> active == null || agency.isActive() == active)
                .sorted((a, b) -> b.createdAt().compareTo(a.createdAt()))
                .map(agency -> toView(agency, workerCounts.getOrDefault(agency.id(), 0L).intValue()))
                .toList();
    }

    /** One agency with its workers, or empty when the id is unknown. */
    @Transactional(readOnly = true)
    public Optional<AgencyDetail> agencyDetail(UUID agencyId) {
        return agencies.findById(agencyId).map(agency -> {
            List<PartnerView> workers = partners.findByAgencyId(agencyId).stream()
                    .sorted((a, b) -> b.createdAt().compareTo(a.createdAt()))
                    .map(worker -> toView(worker, agency.name()))
                    .toList();
            return new AgencyDetail(toView(agency, workers.size()), workers);
        });
    }

    /** The workers of one agency, newest first. Throws when the agency is unknown (admin typo guard). */
    @Transactional(readOnly = true)
    public List<PartnerView> listWorkers(UUID agencyId) {
        TravelAgency agency = agencies.findById(agencyId)
                .orElseThrow(() -> new PromoCodeException.AgencyNotFound(agencyId));
        return partners.findByAgencyId(agencyId).stream()
                .sorted((a, b) -> b.createdAt().compareTo(a.createdAt()))
                .map(worker -> toView(worker, agency.name()))
                .toList();
    }

    /** All street promoters (optionally only (in)active ones), newest first. */
    @Transactional(readOnly = true)
    public List<PartnerView> listPromoters(Boolean active) {
        return partners.findByType(Partner.PartnerType.STREET_PROMOTER).stream()
                .filter(promoter -> active == null || promoter.isActive() == active)
                .sorted((a, b) -> b.createdAt().compareTo(a.createdAt()))
                .map(promoter -> toView(promoter, null))
                .toList();
    }

    /** The filtered code listing, newest first, paged. {@code agencyId} filters via the agency's workers. */
    @Transactional(readOnly = true)
    public Page<PromoCodeView> codes(CodeFilter filter, int page, int size) {
        List<PromoCode> all;
        if (filter.batchId() != null) {
            all = promoCodes.findByBatchId(filter.batchId());
        } else if (filter.partnerId() != null) {
            all = promoCodes.findByPartnerId(filter.partnerId());
        } else {
            all = promoCodes.findAllNewestFirst();
        }

        // The agency filter resolves to the set of its workers' ids.
        java.util.Set<UUID> agencyPartnerIds = filter.agencyId() == null ? null
                : partners.findByAgencyId(filter.agencyId()).stream().map(Partner::id).collect(Collectors.toSet());
        String codeQuery = filter.code() == null || filter.code().isBlank() ? null
                : filter.code().trim().toUpperCase(java.util.Locale.ROOT);

        List<PromoCode> filtered = all.stream()
                .filter(code -> filter.active() == null || code.isActive() == filter.active())
                .filter(code -> codeQuery == null || code.code().contains(codeQuery))
                .filter(code -> agencyPartnerIds == null
                        || (code.partnerId() != null && agencyPartnerIds.contains(code.partnerId())))
                .sorted((a, b) -> b.createdAt().compareTo(a.createdAt()))
                .toList();

        int safePage = PageClamp.page(page);
        int safeSize = PageClamp.size(size);
        int from = safePage * safeSize;
        List<PromoCode> slice = from >= filtered.size() ? List.of()
                : filtered.subList(from, Math.min(from + safeSize, filtered.size()));
        return new Page<>(withPartnerNames(slice), safePage, safeSize, filtered.size());
    }

    /** One code by id, with its attribution name resolved. */
    @Transactional(readOnly = true)
    public Optional<PromoCodeView> code(UUID codeId) {
        return promoCodes.findById(codeId).map(code -> withPartnerNames(List.of(code)).get(0));
    }

    /** All codes of one generated batch — the printable list. Empty list when the batch is unknown. */
    @Transactional(readOnly = true)
    public List<PromoCodeView> batch(UUID batchId) {
        return withPartnerNames(promoCodes.findByBatchId(batchId).stream()
                .sorted((a, b) -> a.code().compareTo(b.code()))
                .toList());
    }

    // ── mapping ──────────────────────────────────────────────────────────────

    /** Map codes to views, resolving every referenced partner name in one batch. */
    private List<PromoCodeView> withPartnerNames(List<PromoCode> codes) {
        Map<UUID, String> names = partnerNames(codes.stream()
                .map(PromoCode::partnerId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet()));
        return codes.stream()
                .map(code -> new PromoCodeView(code.id(), code.code(), code.percentage(), code.travelFrom(),
                        code.travelTill(), code.bookingFrom(), code.bookingTill(), code.serviceType(),
                        code.supplierId(), code.maxRedemptions(), code.redeemedCount(), code.partnerId(),
                        code.partnerId() == null ? null : names.get(code.partnerId()), code.batchId(),
                        code.note(), code.isActive(), code.createdAt(), code.deactivatedAt()))
                .toList();
    }

    private Map<UUID, String> partnerNames(Collection<UUID> partnerIds) {
        if (partnerIds.isEmpty()) {
            return Map.of();
        }
        Map<UUID, Partner> byId = partners.findByIds(partnerIds).stream()
                .collect(Collectors.toMap(Partner::id, Function.identity()));
        Map<UUID, String> names = new HashMap<>();
        byId.values().forEach(partner -> names.put(partner.id(), partner.name()));
        return names;
    }

    private static TravelAgencyView toView(TravelAgency agency, int workerCount) {
        return new TravelAgencyView(agency.id(), agency.name(), agency.contactPerson(), agency.phone(),
                agency.email(), agency.note(), agency.isActive(), workerCount, agency.createdAt(),
                agency.deactivatedAt());
    }

    private static PartnerView toView(Partner partner, String agencyName) {
        return new PartnerView(partner.id(), partner.type(), partner.agencyId(), agencyName, partner.name(),
                partner.phone(), partner.note(), partner.isActive(), partner.createdAt(),
                partner.deactivatedAt());
    }

    /** The optional filters of the code listing — null means "any" on that dimension. */
    public record CodeFilter(String code, UUID partnerId, UUID agencyId, UUID batchId, Boolean active) {
    }

    /** One agency plus its workers — the agency detail response. */
    public record AgencyDetail(TravelAgencyView agency, List<PartnerView> workers) {
    }
}
