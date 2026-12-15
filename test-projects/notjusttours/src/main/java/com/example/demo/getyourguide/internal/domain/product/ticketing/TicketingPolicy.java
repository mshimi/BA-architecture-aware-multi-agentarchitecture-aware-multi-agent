package com.example.demo.getyourguide.internal.domain.product.ticketing;

import com.example.demo.getyourguide.internal.domain.shared.QuantityRange;
import java.util.List;

/** Individual and group ticketing have distinct configuration shapes. */
public sealed interface TicketingPolicy permits TicketingPolicy.Individual, TicketingPolicy.Group {

    Boolean fromCatalog();

    record Individual(List<CategoryDefinition> categories, QuantityRange participantsPerBooking, Boolean fromCatalog)
            implements TicketingPolicy {
        public Individual(List<CategoryDefinition> categories, QuantityRange participants) { this(categories,participants,false); }
        public Individual {
            categories = List.copyOf(categories);
            fromCatalog = Boolean.TRUE.equals(fromCatalog);
        }
    }

    record Group(QuantityRange participantsPerGroup, QuantityRange groupsPerBooking, Boolean fromCatalog)
            implements TicketingPolicy {
        public Group(QuantityRange participants, QuantityRange groups) { this(participants,groups,false); }
        public Group { fromCatalog = Boolean.TRUE.equals(fromCatalog); }
    }
}

