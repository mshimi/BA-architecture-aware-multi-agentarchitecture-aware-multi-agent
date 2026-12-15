package com.example.demo.catalog.internal.web.admin;

import com.example.demo.catalog.ExcursionChannelSourceQueries;
import com.example.demo.catalog.ChannelNetPricePreview;
import java.util.UUID;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;

/** Neutral read-only source transport for authenticated channel preparation. No consumer-module imports. */
@RestController
@PreAuthorize("hasAnyRole('ADMIN','SERVICE')")
@RequestMapping("/api/admin/catalog/channel-sources")
public class ChannelSourceAdminController {
    private final ExcursionChannelSourceQueries sources;
    private final ChannelNetPricePreview prices;
    public ChannelSourceAdminController(ExcursionChannelSourceQueries sources,ChannelNetPricePreview prices) { this.sources=sources;this.prices=prices; }
    @GetMapping("/{id}")
    public ResponseEntity<?> source(@PathVariable UUID id) { return ResponseEntity.of(sources.findById(id)); }
    @GetMapping("/{id}/departure-times")
    public ResponseEntity<?> times(@PathVariable UUID id) { return ResponseEntity.of(sources.departureTimes(id)); }
    @GetMapping("/{id}/pricing-profile")
    public ResponseEntity<?> profile(@PathVariable UUID id) { return ResponseEntity.of(sources.pricingProfile(id)); }
    @PostMapping("/net-preview")
    public QuoteResponse preview(@RequestBody ChannelNetPricePreview.Request request) {
        return prices.preview(request).fold(q->new QuoteResponse(q,null),f->new QuoteResponse(null,f));
    }
    @org.springframework.beans.factory.annotation.Autowired
    private com.example.demo.catalog.ChannelSeatQueries seats;
    @GetMapping("/{id}/seats")
    public ResponseEntity<?> seats(@PathVariable UUID id,@RequestParam java.time.LocalDate from,@RequestParam java.time.LocalDate to){
        return ResponseEntity.of(seats.seats(id,from,to));
    }
    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<?> invalid(IllegalArgumentException failure){return ResponseEntity.unprocessableEntity().body(java.util.Map.of("message",failure.getMessage()));}
    public record QuoteResponse(ChannelNetPricePreview.Quote quote,ChannelNetPricePreview.Failure failure) {}
}
