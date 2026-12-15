package com.example.demo.getyourguide.internal.domain.product.pricing;
import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import com.example.demo.getyourguide.internal.domain.product.SupplierProductId;
import java.time.*;
import java.util.*;
/** GYG-owned dated price snapshots; writes participate in the caller transaction. */
public interface PreparedPrivateDepartureRepository {
    void save(PreparedPrivateDeparture departure);
    Optional<PreparedPrivateDeparture> find(ChannelEnvironment environment,SupplierProductId option,Instant start);
    List<PreparedPrivateDeparture> find(ChannelEnvironment environment,SupplierProductId option,Instant from,Instant until);
}
