package com.example.demo.geography.internal.application;

import com.example.demo.geography.CountryUseCase;
import com.example.demo.geography.GeographyException;
import com.example.demo.shared.domain.Slugs;
import com.example.demo.geography.internal.domain.country.Country;
import com.example.demo.geography.internal.domain.country.CountryRepository;
import com.example.demo.language.Language;
import com.example.demo.shared.annotations.UseCase;
import java.util.Locale;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/** Write handler for the {@link CountryUseCase}. */
@UseCase
class CountryHandler implements CountryUseCase {

    private static final String ENTITY_TYPE = "country";

    private final CountryRepository countries;
    private final CoverImages coverImages;

    CountryHandler(CountryRepository countries, CoverImages coverImages) {
        this.countries = countries;
        this.coverImages = coverImages;
    }

    @Override
    @Transactional
    public UUID create(Create command) {
        String isoCode = command.isoCode() == null ? "" : command.isoCode().trim().toUpperCase(Locale.ROOT);
        if (countries.existsByIsoCode(isoCode)) {
            throw new GeographyException.IsoCodeAlreadyExists(command.isoCode());
        }
        String slug = Slugs.from(command.name().get(Language.ENGLISH));
        if (countries.existsBySlug(slug)) {
            throw new GeographyException.SlugAlreadyExists(slug);
        }
        Country country = Country.register(command.isoCode(), command.name(), slug, command.createdBy());
        if (CoverImages.isPresent(command.image())) {
            country.setCoverImage(coverImages.upload(ENTITY_TYPE, country.id(), command.image()));
        }
        return countries.save(country).id();
    }

    @Override
    @Transactional
    public void updateName(UpdateName command) {
        Country country = require(command.id());
        country.rename(command.name());
        countries.save(country);
    }

    @Override
    @Transactional
    public void changeState(ChangeState command) {
        Country country = require(command.id());
        if (command.active()) {
            country.activate();
        } else {
            country.deactivate();
        }
        countries.save(country);
    }

    @Override
    @Transactional
    public void setCoverImage(SetCoverImage command) {
        Country country = require(command.id());
        UUID previous = country.coverImageId();
        country.setCoverImage(coverImages.upload(ENTITY_TYPE, country.id(), command.image()));
        countries.save(country);
        coverImages.requestDelete(previous);
    }

    @Override
    @Transactional
    public void removeCoverImage(RemoveCoverImage command) {
        Country country = require(command.id());
        UUID previous = country.coverImageId();
        country.removeCoverImage();
        countries.save(country);
        coverImages.requestDelete(previous);
    }

    private Country require(UUID id) {
        return countries.findById(id).orElseThrow(() -> new GeographyException.CountryNotFound(id));
    }
}
