package com.example.demo.catalog.internal.queries;
import com.example.demo.catalog.ChannelSeatQueries;
import com.example.demo.catalog.internal.domain.commercials.ExcursionCommercialsRepository;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;
import org.springframework.stereotype.Service;
@Service
public class ChannelSeatQueriesHandler implements ChannelSeatQueries {
    private final ExcursionCommercialsRepository repository;private final Clock clock;
    public ChannelSeatQueriesHandler(ExcursionCommercialsRepository repository,Clock clock){this.repository=repository;this.clock=clock;}
    public Optional<SeatFacts> seats(UUID excursionId,LocalDate from,LocalDate to){
        if(from==null||to==null||to.isBefore(from)||ChronoUnit.DAYS.between(from,to)>=120)throw new IllegalArgumentException("Seat range must contain 1–120 days");
        // Uncached commercial rules and a fresh ledger window avoid advertising superseded source edits.
        return repository.findByIdForEdit(excursionId).map(source -> new SeatFacts(1,excursionId,source.zone().getId(),
                source.isPublished() && source.confirmationMode().name().equals("INSTANT"),clock.instant(),source.channelSeats(from,to)));
    }
}
