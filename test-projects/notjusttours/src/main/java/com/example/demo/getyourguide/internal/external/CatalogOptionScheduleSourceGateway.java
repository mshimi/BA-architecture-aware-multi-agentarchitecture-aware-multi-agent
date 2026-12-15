package com.example.demo.getyourguide.internal.external;
import com.example.demo.getyourguide.internal.application.ports.OptionScheduleSourceGateway;
import java.util.*;
import org.springframework.stereotype.Component;
/** GYG-owned adapter using the authenticated source HTTP contract. */
@Component
class CatalogOptionScheduleSourceGateway implements OptionScheduleSourceGateway {
    private final CatalogSourceHttpClient catalog;
    CatalogOptionScheduleSourceGateway(CatalogSourceHttpClient catalog) { this.catalog=catalog; }
    public Optional<Source> find(UUID id) { return catalog.get(id,"/departure-times",Source.class); }
}
