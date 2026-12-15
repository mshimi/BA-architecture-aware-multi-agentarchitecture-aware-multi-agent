package com.example.demo.promocode.internal.web;

import com.example.demo.promocode.internal.application.PromoCodeHandler;
import com.example.demo.promocode.internal.queries.PromoCodeQueriesHandler;
import com.example.demo.promocode.internal.queries.PromoCodeReport;
import com.example.demo.promocode.internal.queries.PromoCodeReportQueriesHandler;
import com.example.demo.promocode.internal.queries.PromoCodeView;
import com.example.demo.security.CurrentAdmin;
import com.example.demo.security.UserRole;
import com.example.demo.shared.Page;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.supplier.ServiceType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.net.URI;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Admin API for promo codes ({@code /api/admin/promo-codes}; ROLE_ADMIN via the global admin rule):
 * create a single code (custom or generated value), generate a partner's printable batch, list with
 * filters (a worker's print list = {@code ?partnerId=}), inspect one, fetch a whole batch for printing,
 * and deactivate.
 */
@RestController
@RequestMapping("/api/admin/promo-codes")
class PromoCodeAdminController {

    private final PromoCodeHandler promoCodes;
    private final PromoCodeQueriesHandler queries;
    private final PromoCodeReportQueriesHandler reports;

    PromoCodeAdminController(PromoCodeHandler promoCodes, PromoCodeQueriesHandler queries,
            PromoCodeReportQueriesHandler reports) {
        this.promoCodes = promoCodes;
        this.queries = queries;
        this.reports = reports;
    }

    /** Create one code. Without {@code code} a value is generated; with it, the custom value is used. */
    @PostMapping
    ResponseEntity<CreatedCodeResponse> create(@Valid @RequestBody CreateCodeRequest request,
            @CurrentAdmin UserRole.AdminRole admin) {
        PromoCodeHandler.CreatedCode created = promoCodes.create(new PromoCodeHandler.CreateCode(
                request.code(), request.percentage(), request.travelFrom(), request.travelTill(),
                request.bookingFrom(), request.bookingTill(), request.serviceType(), request.supplierId(),
                request.maxRedemptions(), request.partnerId(), request.note(), admin.id(),
                new PromoCodeHandler.Targeting(
                        request.customerIds() == null ? Set.of() : request.customerIds(),
                        request.activatesAt(), request.minSpendAmount(), request.maxDiscountAmount(),
                        request.moneyCurrency())));
        return ResponseEntity.created(URI.create("/api/admin/promo-codes/" + created.id()))
                .body(new CreatedCodeResponse(created.id(), created.code()));
    }

    /** Generate a batch of codes for a partner — the printable list, returned in full. */
    @PostMapping("/batch")
    ResponseEntity<BatchResponse> generateBatch(@Valid @RequestBody GenerateBatchRequest request,
            @CurrentAdmin UserRole.AdminRole admin) {
        UUID batchId = promoCodes.generateBatch(new PromoCodeHandler.GenerateBatch(
                request.partnerId(), request.count(), request.percentage(), request.travelFrom(),
                request.travelTill(), request.bookingFrom(), request.bookingTill(), request.serviceType(),
                request.supplierId(), request.maxRedemptions(), request.note(), admin.id()));
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(new BatchResponse(batchId, queries.batch(batchId)));
    }

    /** The filtered code listing; a worker's print list is {@code ?partnerId=}, a sheet reprint {@code ?batchId=}. */
    @GetMapping
    Page<PromoCodeView> list(@RequestParam(name = "code", required = false) String code,
            @RequestParam(name = "partnerId", required = false) UUID partnerId,
            @RequestParam(name = "agencyId", required = false) UUID agencyId,
            @RequestParam(name = "batchId", required = false) UUID batchId,
            @RequestParam(name = "active", required = false) Boolean active,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "50") int size) {
        return queries.codes(new PromoCodeQueriesHandler.CodeFilter(code, partnerId, agencyId, batchId, active),
                Math.max(0, page), Math.clamp(size, 1, 200));
    }

    @GetMapping("/{id}")
    ResponseEntity<PromoCodeView> get(@PathVariable UUID id) {
        return queries.code(id)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    /** All codes of one generated batch — the print endpoint. */
    @GetMapping("/batches/{batchId}")
    BatchResponse batch(@PathVariable UUID batchId) {
        return new BatchResponse(batchId, queries.batch(batchId));
    }

    /**
     * The performance report for the whole estate — every code with its standing and reversed use, the money it
     * took off (per currency, never summed across them) and who it reached. Optional {@code active} /
     * {@code partnerId} / {@code batchId} narrow which codes appear; {@code from} / {@code till} (inclusive
     * UTC dates, same vocabulary as the analytics reports) window the use figures on when the redemption
     * happened — "what did partner X's codes do in August" is one request.
     *
     * <p>Deliberately unpaginated, unlike the listing: a report is read as a whole and exported, and slicing it
     * would make the totals disagree with the rows beneath them.
     */
    @GetMapping("/report")
    PromoCodeReport.EstateReport report(@RequestParam(name = "active", required = false) Boolean active,
            @RequestParam(name = "partnerId", required = false) UUID partnerId,
            @RequestParam(name = "batchId", required = false) UUID batchId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate till) {
        return reports.estate(new PromoCodeReportQueriesHandler.ReportFilter(active, partnerId, batchId,
                from == null ? null : from.atStartOfDay(ZoneOffset.UTC).toInstant(),
                till == null ? null : till.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant()));
    }

    /** One code's report: the same summary row, plus every individual redemption behind those numbers. */
    @GetMapping("/{id}/report")
    ResponseEntity<PromoCodeReport.CodeDetailReport> codeReport(@PathVariable UUID id) {
        return reports.code(id)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PostMapping("/{id}/deactivate")
    ResponseEntity<Void> deactivate(@PathVariable UUID id, @CurrentAdmin UserRole.AdminRole admin) {
        promoCodes.deactivate(id, admin.id());
        return ResponseEntity.noContent().build();
    }

    /**
     * Creating one code. The last five fields are the optional targeting: {@code customerIds} reserves the code
     * for named customers (one use each, and guests are refused outright — with no id there is nothing to check
     * the allowance against), {@code activatesAt} schedules it, and the money rules need
     * {@code moneyCurrency} whenever either is given.
     */
    record CreateCodeRequest(String code, @Min(1) @Max(100) int percentage, LocalDate travelFrom,
            LocalDate travelTill, LocalDate bookingFrom, LocalDate bookingTill, ServiceType serviceType,
            UUID supplierId, @Min(1) Integer maxRedemptions, UUID partnerId, String note,
            @Size(max = 500) Set<UUID> customerIds, Instant activatesAt,
            @PositiveOrZero BigDecimal minSpendAmount, @Positive BigDecimal maxDiscountAmount,
            Currency moneyCurrency) {
    }

    record GenerateBatchRequest(@NotNull UUID partnerId, @Min(1) @Max(500) int count,
            @Min(1) @Max(100) int percentage, LocalDate travelFrom, LocalDate travelTill,
            LocalDate bookingFrom, LocalDate bookingTill, ServiceType serviceType, UUID supplierId,
            @Min(1) Integer maxRedemptions, String note) {
    }

    record CreatedCodeResponse(UUID id, String code) {
    }

    record BatchResponse(UUID batchId, List<PromoCodeView> codes) {
    }
}
