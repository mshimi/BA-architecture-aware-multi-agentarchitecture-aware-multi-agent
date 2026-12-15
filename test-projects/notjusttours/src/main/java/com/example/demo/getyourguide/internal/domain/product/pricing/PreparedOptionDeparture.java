package com.example.demo.getyourguide.internal.domain.product.pricing;
import com.example.demo.getyourguide.internal.domain.product.SupplierProductId;
import com.example.demo.getyourguide.internal.domain.shared.*;
import java.time.*;
import java.util.*;
/** GYG-owned dated category prices. Capacity is read separately from the live local claim ledger. */
public record PreparedOptionDeparture(ChannelEnvironment environment,SupplierProductId supplierProductId,
        long optionRevision,long configurationVersion,Departure departure,List<CategoryRetailPrice> prices,
        Instant preparedAt,Instant validUntil,Long sourceRevision) {
    public PreparedOptionDeparture { prices=List.copyOf(prices);if(prices.isEmpty())throw new IllegalArgumentException("Complete category prices required"); }
    public Instant start(){return OffsetDateTime.of(departure.date(),departure.startTime(),departure.offset()).toInstant();}
}
