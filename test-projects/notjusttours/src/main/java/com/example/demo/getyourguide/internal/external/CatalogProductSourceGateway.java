package com.example.demo.getyourguide.internal.external;
import com.example.demo.getyourguide.internal.application.ports.ProductSourceGateway;
import java.util.*;
import org.springframework.stereotype.Component;
/** GYG-owned adapter using the authenticated source HTTP contract. */
@Component
class CatalogProductSourceGateway implements ProductSourceGateway {
    private final CatalogSourceHttpClient catalog;
    CatalogProductSourceGateway(CatalogSourceHttpClient catalog) { this.catalog=catalog; }
    public Optional<Source> find(UUID id) { return catalog.get(id,"",CatalogSourceHttpClient.Source.class).map(source -> new Source(source.excursionId(),source.title(),source.description(),source.mediaIds(),
            "REQUIRED".equals(source.pickupRequirement()),!"UNAVAILABLE".equals(source.pickupRequirement()),source.meetingPointAddress(),
            source.transfers().stream().map(t->new Transfer(t.ruleId(),t.areaId(),t.cityId(),t.currency(),t.amount(),t.earliestMinutes(),t.latestMinutes())).toList(),
            source.destinationCity(),source.destinationCountry())); }
}
