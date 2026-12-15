package com.example.demo.geography.internal.application;

import com.example.demo.geography.GeographyException;
import com.example.demo.geography.SiteUseCase;
import com.example.demo.shared.domain.Slugs;
import com.example.demo.geography.internal.domain.country.CountryRepository;
import com.example.demo.geography.internal.domain.site.Coordinates;
import com.example.demo.geography.internal.domain.site.Site;
import com.example.demo.geography.internal.domain.site.SiteRepository;
import com.example.demo.language.Language;
import com.example.demo.shared.annotations.UseCase;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/** Write handler for the {@link SiteUseCase}. */
@UseCase
class SiteHandler implements SiteUseCase {

    private final SiteRepository sites;
    private final CountryRepository countries;

    SiteHandler(SiteRepository sites, CountryRepository countries) {
        this.sites = sites;
        this.countries = countries;
    }

    @Override
    @Transactional
    public UUID create(Create command) {
        if (countries.findById(command.countryId()).isEmpty()) {
            throw new GeographyException.CountryNotFound(command.countryId());
        }
        Coordinates coordinates = new Coordinates(command.lat(), command.lng());
        String slug = Slugs.from(command.name().get(Language.ENGLISH));
        if (sites.existsBySlug(slug)) {
            throw new GeographyException.SlugAlreadyExists(slug);
        }
        Site site = Site.add(command.countryId(), command.name(), command.sea(), command.activities(),
                coordinates, slug, command.createdBy());
        return sites.save(site).id();
    }

    @Override
    @Transactional
    public void updateName(UpdateName command) {
        Site site = require(command.id());
        site.rename(command.name());
        sites.save(site);
    }

    @Override
    @Transactional
    public void setSea(SetSea command) {
        Site site = require(command.id());
        site.setSea(command.sea());
        sites.save(site);
    }

    @Override
    @Transactional
    public void setActivities(SetActivities command) {
        Site site = require(command.id());
        site.setActivities(command.activities());
        sites.save(site);
    }

    @Override
    @Transactional
    public void setCoordinates(SetCoordinates command) {
        Site site = require(command.id());
        site.setCoordinates(new Coordinates(command.lat(), command.lng()));
        sites.save(site);
    }

    @Override
    @Transactional
    public void changeState(ChangeState command) {
        Site site = require(command.id());
        if (command.active()) {
            site.activate();
        } else {
            site.deactivate();
        }
        sites.save(site);
    }

    private Site require(UUID id) {
        return sites.findById(id).orElseThrow(() -> new GeographyException.SiteNotFound(id));
    }
}
