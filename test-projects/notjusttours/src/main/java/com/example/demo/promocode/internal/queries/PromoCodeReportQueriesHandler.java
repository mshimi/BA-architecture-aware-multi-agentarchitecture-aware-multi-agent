package com.example.demo.promocode.internal.queries;

import com.example.demo.promocode.internal.domain.Partner;
import com.example.demo.promocode.internal.domain.PartnerRepository;
import com.example.demo.promocode.internal.domain.PromoCode;
import com.example.demo.promocode.internal.domain.PromoCodeRedemption;
import com.example.demo.promocode.internal.domain.PromoCodeRedemptionRepository;
import com.example.demo.promocode.internal.domain.PromoCodeRedemptionRepository.RedemptionCount;
import com.example.demo.promocode.internal.domain.PromoCodeRedemptionRepository.RedemptionMoney;
import com.example.demo.promocode.internal.domain.PromoCodeRepository;
import com.example.demo.promocode.internal.domain.TravelAgency;
import com.example.demo.promocode.internal.domain.TravelAgencyRepository;
import com.example.demo.promocode.internal.queries.PromoCodeReport.CodeDetailReport;
import com.example.demo.promocode.internal.queries.PromoCodeReport.CodeReportRow;
import com.example.demo.promocode.internal.queries.PromoCodeReport.EstateReport;
import com.example.demo.promocode.internal.queries.PromoCodeReport.MoneyTotal;
import com.example.demo.promocode.internal.queries.PromoCodeReport.RedemptionLine;
import com.example.demo.promocode.internal.queries.PromoCodeReport.Totals;
import com.example.demo.shared.annotations.Queries;
import com.example.demo.shared.domain.money.Currency;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.transaction.annotation.Transactional;

/**
 * The promo code report — performance rather than configuration, for the whole estate or one code.
 *
 * <p>Cost is three queries regardless of how many codes exist: the codes themselves, one grouped count query and
 * one grouped money query. The alternative — asking the redemption table per code — is the N+1 that would make
 * this endpoint unusable exactly when it becomes interesting, once a few hundred batch codes are in circulation.
 *
 * <p>A code with no redemptions still gets a row, with zeroes. An estate report that silently omitted the codes
 * nobody used would hide the most actionable fact in it.
 */
@Queries
public class PromoCodeReportQueriesHandler {

    private final PromoCodeRepository promoCodes;
    private final PromoCodeRedemptionRepository redemptions;
    private final PartnerRepository partners;
    private final TravelAgencyRepository agencies;

    PromoCodeReportQueriesHandler(PromoCodeRepository promoCodes, PromoCodeRedemptionRepository redemptions,
            PartnerRepository partners, TravelAgencyRepository agencies) {
        this.promoCodes = promoCodes;
        this.redemptions = redemptions;
        this.partners = partners;
        this.agencies = agencies;
    }

    /**
     * The whole estate, optionally narrowed. Ordered by standing use, descending — the report is read to find
     * out what worked, so the codes that worked go at the top; creation order answers a different question.
     *
     * <p>A {@code from}/{@code till} window narrows the USE figures (counts, money, reach, first/last) to
     * redemptions made inside it; the code rows themselves are not windowed, so a code with no use in the
     * period still shows, with zeroes. {@code redeemedCount} stays the lifetime figure — it is the
     * configuration-side counter the cap is enforced against, not a period statistic.
     */
    @Transactional(readOnly = true)
    public EstateReport estate(ReportFilter filter) {
        List<PromoCode> codes = promoCodes.findAllNewestFirst().stream()
                .filter(code -> filter.active() == null || code.isActive() == filter.active())
                .filter(code -> filter.partnerId() == null || filter.partnerId().equals(code.partnerId()))
                .filter(code -> filter.batchId() == null || filter.batchId().equals(code.batchId()))
                .toList();

        Attribution attribution = attributionFor(codes);
        Map<UUID, RedemptionCount> counts = index(redemptions.countsByCode(filter.from(), filter.till()));
        Map<UUID, List<RedemptionMoney>> money = redemptions.moneyByCode(filter.from(), filter.till()).stream()
                .collect(Collectors.groupingBy(RedemptionMoney::promoCodeId));

        List<CodeReportRow> rows = codes.stream()
                .map(code -> row(code, attribution, counts.get(code.id()),
                        money.getOrDefault(code.id(), List.of())))
                // Never used sinks to the bottom; among equals, the most recently used first.
                .sorted(Comparator.comparingLong(CodeReportRow::standingRedemptions).reversed()
                        .thenComparing(CodeReportRow::lastRedeemedAt,
                                Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();

        return new EstateReport(rows, totals(rows));
    }

    /** One code with every use behind its numbers, whole-life (never windowed), or empty when unknown. */
    @Transactional(readOnly = true)
    public Optional<CodeDetailReport> code(UUID codeId) {
        return promoCodes.findById(codeId).map(code -> {
            List<PromoCode> one = List.of(code);
            Map<UUID, RedemptionCount> counts = index(redemptions.countsByCode(null, null));
            Map<UUID, List<RedemptionMoney>> money = redemptions.moneyByCode(null, null).stream()
                    .collect(Collectors.groupingBy(RedemptionMoney::promoCodeId));

            CodeReportRow summary = row(code, attributionFor(one), counts.get(code.id()),
                    money.getOrDefault(code.id(), List.of()));

            List<RedemptionLine> lines = redemptions.findByPromoCodeIdNewestFirst(code.id()).stream()
                    .map(PromoCodeReportQueriesHandler::line)
                    .toList();
            return new CodeDetailReport(summary, lines);
        });
    }

    // ── mapping ──────────────────────────────────────────────────────────────

    private static CodeReportRow row(PromoCode code, Attribution attribution, RedemptionCount count,
            List<RedemptionMoney> money) {
        long total = count == null ? 0 : count.total();
        long standing = count == null ? 0 : count.standing();

        UUID partnerId = code.partnerId();
        UUID agencyId = partnerId == null ? null : attribution.agencyIds().get(partnerId);

        return new CodeReportRow(code.id(), code.code(), code.percentage(), code.isActive(),
                partnerId, partnerId == null ? null : attribution.partnerNames().get(partnerId),
                agencyId, agencyId == null ? null : attribution.agencyNames().get(agencyId),
                code.batchId(), code.maxRedemptions(), code.redeemedCount(),
                standing, total - standing, count == null ? 0 : count.distinctCustomers(),
                totalsOf(money, RedemptionMoney::standingAmount),
                totalsOf(money, RedemptionMoney::reversedAmount),
                count == null ? 0 : count.withoutAmount(),
                code.customerIds() == null ? 0 : code.customerIds().size(),
                count == null ? null : count.firstAt(), count == null ? null : count.lastAt(),
                code.bookingFrom(), code.bookingTill(), code.createdAt());
    }

    private static RedemptionLine line(PromoCodeRedemption redemption) {
        return new RedemptionLine(redemption.orderId(), redemption.customerId(), redemption.discountAmount(),
                redemption.discountCurrency(), redemption.redeemedAt(), redemption.reversedAt());
    }

    /** Sum one side of the money rows per currency, dropping the currencies that came to nothing. */
    private static List<MoneyTotal> totalsOf(List<RedemptionMoney> money,
            Function<RedemptionMoney, BigDecimal> side) {
        Map<Currency, BigDecimal> byCurrency = new LinkedHashMap<>();
        for (RedemptionMoney row : money) {
            BigDecimal amount = side.apply(row);
            if (amount == null || amount.signum() == 0) {
                continue;
            }
            byCurrency.merge(row.currency(), amount, BigDecimal::add);
        }
        return byCurrency.entrySet().stream()
                .map(entry -> new MoneyTotal(entry.getKey(), entry.getValue()))
                .toList();
    }

    private static Totals totals(List<CodeReportRow> rows) {
        List<MoneyTotal> given = mergeTotals(rows.stream().map(CodeReportRow::discountGiven).toList());
        List<MoneyTotal> reversed = mergeTotals(rows.stream().map(CodeReportRow::discountReversed).toList());
        return new Totals(
                rows.size(),
                (int) rows.stream().filter(CodeReportRow::active).count(),
                (int) rows.stream().filter(row -> row.standingRedemptions() > 0).count(),
                rows.stream().mapToLong(CodeReportRow::standingRedemptions).sum(),
                rows.stream().mapToLong(CodeReportRow::reversedRedemptions).sum(),
                // Summed per code, so somebody who used two different codes counts twice. The alternative — one
                // distinct-customer query over the whole estate — answers "how many people used any code", which
                // is a different question and does not add up from the rows on screen.
                rows.stream().mapToLong(CodeReportRow::distinctCustomers).sum(),
                given, reversed,
                rows.stream().mapToLong(CodeReportRow::redemptionsWithoutAmount).sum());
    }

    private static List<MoneyTotal> mergeTotals(List<List<MoneyTotal>> parts) {
        Map<Currency, BigDecimal> byCurrency = new LinkedHashMap<>();
        parts.forEach(part -> part.forEach(total ->
                byCurrency.merge(total.currency(), total.amount(), BigDecimal::add)));
        return byCurrency.entrySet().stream()
                .map(entry -> new MoneyTotal(entry.getKey(), entry.getValue()))
                .toList();
    }

    private static Map<UUID, RedemptionCount> index(List<RedemptionCount> counts) {
        return counts.stream().collect(Collectors.toMap(RedemptionCount::promoCodeId, Function.identity()));
    }

    /** Resolve every partner and agency name the given codes reference, in two queries. */
    private Attribution attributionFor(List<PromoCode> codes) {
        List<UUID> partnerIds = codes.stream()
                .map(PromoCode::partnerId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        if (partnerIds.isEmpty()) {
            return new Attribution(Map.of(), Map.of(), Map.of());
        }
        List<Partner> found = partners.findByIds(partnerIds);
        Map<UUID, String> partnerNames = found.stream()
                .collect(Collectors.toMap(Partner::id, Partner::name));
        Map<UUID, UUID> agencyIds = found.stream()
                .filter(partner -> partner.agencyId() != null)
                .collect(Collectors.toMap(Partner::id, Partner::agencyId));

        List<UUID> wanted = new ArrayList<>(agencyIds.values().stream().distinct().toList());
        Map<UUID, String> agencyNames = wanted.isEmpty() ? Map.of()
                : agencies.findAll().stream()
                        .filter(agency -> wanted.contains(agency.id()))
                        .collect(Collectors.toMap(TravelAgency::id, TravelAgency::name));

        return new Attribution(partnerNames, agencyIds, agencyNames);
    }

    private record Attribution(Map<UUID, String> partnerNames, Map<UUID, UUID> agencyIds,
            Map<UUID, String> agencyNames) {
    }

    /**
     * How the estate report is narrowed. Every field optional; all null means the whole estate, whole life.
     * {@code from}/{@code till} window the use figures on {@code redeemedAt}, half-open {@code [from, till)}.
     */
    public record ReportFilter(Boolean active, UUID partnerId, UUID batchId, Instant from, Instant till) {

        public ReportFilter {
            if (from != null && till != null && !from.isBefore(till)) {
                throw new IllegalArgumentException("the report window must start before it ends");
            }
        }
    }
}
