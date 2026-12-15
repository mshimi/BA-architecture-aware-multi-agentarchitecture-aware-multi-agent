package com.example.demo.excursionref.internal.application;

import com.example.demo.excursionref.ExcursionRefEvent;
import com.example.demo.excursionref.ExcursionRefException;
import com.example.demo.excursionref.InfoItemUseCase;
import com.example.demo.excursionref.InfoType;
import com.example.demo.excursionref.internal.domain.infoitem.InfoItem;
import com.example.demo.excursionref.internal.domain.infoitem.InfoItemRepository;
import com.example.demo.shared.annotations.UseCase;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.annotation.Transactional;

/** Write handler for the {@link InfoItemUseCase}. */
@UseCase
class InfoItemHandler implements InfoItemUseCase {

    private final InfoItemRepository infoItems;
    private final ApplicationEventPublisher events;

    InfoItemHandler(InfoItemRepository infoItems, ApplicationEventPublisher events) {
        this.infoItems = infoItems;
        this.events = events;
    }

    @Override
    @Transactional
    public UUID create(Create command) {
        // No position given → after the type's current last one; a default of 0 would jump every new row to the front.
        int sortOrder = command.sortOrder() != null ? command.sortOrder() : infoItems.nextSortOrder(command.type());
        InfoItem item = InfoItem.create(command.text(), command.type(), sortOrder, command.createdBy());
        return infoItems.save(item).id();
    }

    @Override
    @Transactional
    public void updateText(UpdateText command) {
        InfoItem item = require(command.id());
        item.updateText(command.text());
        infoItems.save(item);
    }

    @Override
    @Transactional
    public void changeType(ChangeType command) {
        InfoItem item = require(command.id());
        InfoType before = item.type();
        item.changeType(command.type());
        if (before != command.type()) {
            // Positions are a sequence per type: a moved item joins its new type at the end (an explicit sortOrder
            // in the same PATCH still wins — ExcursionRefPatches applies it after this).
            item.reposition(infoItems.nextSortOrder(command.type()));
        }
        infoItems.save(item);
    }

    @Override
    @Transactional
    public void changeState(ChangeState command) {
        InfoItem item = require(command.id());
        if (command.active()) {
            item.activate();
        } else {
            item.deactivate();
        }
        infoItems.save(item);
    }

    @Override
    @Transactional
    public void changeSortOrder(ChangeSortOrder command) {
        InfoItem item = require(command.id());
        item.changeSortOrder(command.sortOrder());
        infoItems.save(item);
    }

    /**
     * Every item of ONE type in one transaction: positions are the list indexes, applied through {@code reposition}
     * (no per-row event), then ONE {@code InfoItemsReordered(type)} for the read-side cache.
     */
    @Override
    @Transactional
    public void reorder(Reorder command) {
        List<InfoItem> all = infoItems.findAllByType(command.type());
        Map<UUID, InfoItem> byId = all.stream().collect(Collectors.toMap(InfoItem::id, Function.identity()));
        Reorders.requireComplete(command.type().name().toLowerCase().replace('_', ' ') + " info item",
                command.ids(), byId.keySet());
        for (int i = 0; i < command.ids().size(); i++) {
            byId.get(command.ids().get(i)).reposition(i);
        }
        infoItems.saveAll(all);
        events.publishEvent(new ExcursionRefEvent.InfoItemsReordered(command.type()));
    }

    private InfoItem require(UUID id) {
        return infoItems.findById(id).orElseThrow(() -> new ExcursionRefException.InfoItemNotFound(id));
    }
}
