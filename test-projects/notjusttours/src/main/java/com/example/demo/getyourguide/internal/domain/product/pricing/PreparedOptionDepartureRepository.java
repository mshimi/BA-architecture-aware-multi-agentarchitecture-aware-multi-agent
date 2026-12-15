package com.example.demo.getyourguide.internal.domain.product.pricing;
import com.example.demo.getyourguide.internal.domain.product.SupplierProductId;
import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import java.time.Instant;
import java.util.List;
public interface PreparedOptionDepartureRepository {
    /** Caller owns the transaction; updates one option/date/time without affecting sibling options. */
    void save(PreparedOptionDeparture departure);
    List<PreparedOptionDeparture> find(ChannelEnvironment environment,SupplierProductId option,Instant from,Instant until);
}
