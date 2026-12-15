package com.example.demo.excursionref.internal.application;

import com.example.demo.excursionref.BookingFieldUseCase;
import com.example.demo.excursionref.ExcursionRefException;
import com.example.demo.excursionref.internal.domain.bookingfield.BookingField;
import com.example.demo.excursionref.internal.domain.bookingfield.BookingFieldRepository;
import com.example.demo.shared.annotations.UseCase;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/** Write handler for the {@link BookingFieldUseCase}. */
@UseCase
class BookingFieldHandler implements BookingFieldUseCase {

    private final BookingFieldRepository bookingFields;

    BookingFieldHandler(BookingFieldRepository bookingFields) {
        this.bookingFields = bookingFields;
    }

    @Override
    @Transactional
    public UUID create(Create command) {
        String code = RequiredEnglish.slugOf(command.label(), "label");
        if (bookingFields.existsByCode(code)) {
            throw new ExcursionRefException.SlugAlreadyExists(code);
        }
        BookingField field = BookingField.register(code, command.type(), command.selectOptions(),
                command.label(), command.placeholder(), command.helpText(), command.prefillSource(),
                command.sortOrder(), command.createdBy());
        return bookingFields.save(field).id();
    }

    @Override
    @Transactional
    public void updateContent(UpdateContent command) {
        BookingField field = require(command.id());
        field.updateContent(command.label(), command.placeholder(), command.helpText(), command.prefillSource());
        bookingFields.save(field);
    }

    @Override
    @Transactional
    public void configure(Configure command) {
        BookingField field = require(command.id());
        field.configure(command.type(), command.selectOptions());
        bookingFields.save(field);
    }

    @Override
    @Transactional
    public void changeState(ChangeState command) {
        BookingField field = require(command.id());
        if (command.active()) {
            field.activate();
        } else {
            field.deactivate();
        }
        bookingFields.save(field);
    }

    @Override
    @Transactional
    public void changeSortOrder(ChangeSortOrder command) {
        BookingField field = require(command.id());
        field.changeSortOrder(command.sortOrder());
        bookingFields.save(field);
    }

    private BookingField require(UUID id) {
        return bookingFields.findById(id).orElseThrow(() -> new ExcursionRefException.BookingFieldNotFound(id));
    }
}
