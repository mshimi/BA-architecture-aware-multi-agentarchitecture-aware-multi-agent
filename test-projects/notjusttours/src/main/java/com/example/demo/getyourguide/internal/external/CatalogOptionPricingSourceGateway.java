package com.example.demo.getyourguide.internal.external;
import com.example.demo.getyourguide.internal.application.ports.OptionPricingSourceGateway;
import java.util.*;
import org.springframework.stereotype.Component;
/** GYG-owned adapter using the authenticated source HTTP contract. */
@Component
class CatalogOptionPricingSourceGateway implements OptionPricingSourceGateway {
    private final CatalogSourceHttpClient catalog;
    CatalogOptionPricingSourceGateway(CatalogSourceHttpClient catalog) { this.catalog=catalog; }
    public Optional<Source> find(UUID id) { return catalog.get(id,"/pricing-profile",Source.class); }
}
