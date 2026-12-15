package com.example.demo.getyourguide.internal.application.ports;

import com.example.demo.shared.domain.i18n.Translated;
import java.util.List;
import java.math.BigDecimal;
import com.example.demo.shared.domain.money.Currency;
import java.util.Optional;
import java.util.UUID;

/** Source facts needed at draft creation, independent of catalog implementation classes. */
public interface ProductSourceGateway {
    Optional<Source> find(UUID excursionId);
    record Source(UUID id, Translated<String> title, Translated<String> description, List<UUID> mediaIds,
                  boolean pickupRequired, boolean pickupAvailable, String meetingPointAddress,
                  List<Transfer> transfers, String destinationCity, String destinationCountry) {
        public Source(UUID id, Translated<String> title, Translated<String> description, List<UUID> mediaIds,
                      boolean pickupRequired, boolean pickupAvailable, String meetingPointAddress, List<Transfer> transfers) {
            this(id, title, description, mediaIds, pickupRequired, pickupAvailable, meetingPointAddress, transfers, null, null);
        }
    }
    record Transfer(UUID ruleId, UUID areaId, UUID cityId, Currency currency, BigDecimal amount,
                    int earliestMinutes, int latestMinutes) {}
}

