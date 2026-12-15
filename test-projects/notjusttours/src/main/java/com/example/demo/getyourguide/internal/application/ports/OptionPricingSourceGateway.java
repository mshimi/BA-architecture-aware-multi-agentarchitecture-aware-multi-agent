package com.example.demo.getyourguide.internal.application.ports;

import com.example.demo.shared.domain.money.Currency;
import java.util.Optional;
import java.util.UUID;

/** Source costing metadata only; dated costs and offers remain owned by catalog. */
public interface OptionPricingSourceGateway {
    Optional<Source> find(UUID excursionId);
    record Source(Currency costCurrency, boolean groupCosting, Integer minimumAge, boolean childrenAllowed,
                  Integer minimumParticipants, Integer maximumParticipants, java.util.List<ChildPolicy> childPolicies) {
        public Source(Currency currency,boolean group,Integer age,boolean children) { this(currency,group,age,children,null,null,null); }
        public Source(Currency currency,boolean group) { this(currency,group,null,true); }
    }
    record ChildPolicy(String usage,java.util.List<ChildBand> bands) {}
    record ChildBand(int ageFrom,int ageTo,int percentage) {}
}
