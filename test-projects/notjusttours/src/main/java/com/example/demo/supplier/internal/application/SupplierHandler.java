package com.example.demo.supplier.internal.application;

import com.example.demo.shared.annotations.UseCase;
import com.example.demo.supplier.SignupFlow;
import com.example.demo.supplier.SupplierException;
import com.example.demo.supplier.SupplierUseCase;
import com.example.demo.shared.domain.Slugs;
import com.example.demo.supplier.internal.domain.supplier.Address;
import com.example.demo.supplier.internal.domain.supplier.CompanyDetails;
import com.example.demo.supplier.internal.domain.supplier.CompanyProfile;
import com.example.demo.supplier.internal.domain.supplier.PayoutDetails;
import com.example.demo.supplier.internal.domain.supplier.Supplier;
import com.example.demo.supplier.internal.domain.supplier.SupplierRepository;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/** Write handler for the {@link SupplierUseCase}. */
@UseCase
class SupplierHandler implements SupplierUseCase {

    private final SupplierRepository suppliers;
    private final SupplierLogos logos;

    SupplierHandler(SupplierRepository suppliers, SupplierLogos logos) {
        this.suppliers = suppliers;
        this.logos = logos;
    }

    @Override
    @Transactional
    public UUID register(Register c) {
        CompanyProfile profile = new CompanyProfile(
                c.companyName(), c.reservationEmail(), c.ownerEmail(), c.phone(), c.country(), c.description());
        String slug = Slugs.from(profile.companyName());
        if (suppliers.existsBySlug(slug)) {
            throw new SupplierException.SlugAlreadyExists(slug);
        }
        Supplier supplier = Supplier.register(profile, SignupFlow.ADMIN_CREATED, c.createdBy());
        if (SupplierLogos.isPresent(c.image())) {
            supplier.setLogo(logos.upload(supplier.id(), c.image()));
        }
        return suppliers.save(supplier).id();
    }

    @Override
    @Transactional
    public void updateProfile(UpdateProfile c) {
        Supplier supplier = require(c.id());
        supplier.updateProfile(new CompanyProfile(
                c.companyName(), c.reservationEmail(), c.ownerEmail(), c.phone(), c.country(), c.description()));
        suppliers.save(supplier);
    }

    @Override
    @Transactional
    public void updateDetails(UpdateDetails c) {
        Supplier supplier = require(c.id());
        Address address = new Address(c.addressLine1(), c.addressLine2(), c.city(), c.postalCode());
        // Preserve the logo — it is managed by its own upload/remove flow, not by a details edit.
        UUID logoImageId = supplier.details().logoImageId();
        supplier.updateDetails(new CompanyDetails(
                c.vatNumber(), c.registrationNumber(), address, c.websiteURL(), logoImageId));
        suppliers.save(supplier);
    }

    @Override
    @Transactional
    public void assignService(AssignService c) {
        Supplier supplier = require(c.id());
        supplier.assignService(c.service());
        suppliers.save(supplier);
    }

    @Override
    @Transactional
    public void removeService(RemoveService c) {
        Supplier supplier = require(c.id());
        supplier.removeService(c.service());
        suppliers.save(supplier);
    }

    @Override
    @Transactional
    public void assignPayout(AssignPayout c) {
        Supplier supplier = require(c.id());
        supplier.assignPayout(new PayoutDetails(
                c.accountHolderName(), c.iban(), c.bicSwift(), c.bankName(), c.bankCountry(), c.currency()));
        suppliers.save(supplier);
    }

    @Override
    @Transactional
    public void removePayout(RemovePayout c) {
        Supplier supplier = require(c.id());
        supplier.removePayout(c.currency());
        suppliers.save(supplier);
    }

    @Override
    @Transactional
    public void validate(Validate c) {
        Supplier supplier = require(c.id());
        supplier.validate(c.validatedBy());
        suppliers.save(supplier);
    }

    @Override
    @Transactional
    public void invalidate(Invalidate c) {
        Supplier supplier = require(c.id());
        supplier.invalidate();
        suppliers.save(supplier);
    }

    @Override
    @Transactional
    public void activate(Activate c) {
        Supplier supplier = require(c.id());
        supplier.activate();
        suppliers.save(supplier);
    }

    @Override
    @Transactional
    public void suspend(Suspend c) {
        Supplier supplier = require(c.id());
        supplier.suspend(c.note());
        suppliers.save(supplier);
    }

    @Override
    @Transactional
    public void deactivate(Deactivate c) {
        Supplier supplier = require(c.id());
        supplier.deactivate();
        suppliers.save(supplier);
    }

    @Override
    @Transactional
    public void setLogo(SetLogo c) {
        Supplier supplier = require(c.id());
        UUID previous = supplier.details().logoImageId();
        supplier.setLogo(logos.upload(supplier.id(), c.image()));
        suppliers.save(supplier);
        logos.requestDelete(previous);
    }

    @Override
    @Transactional
    public void removeLogo(RemoveLogo c) {
        Supplier supplier = require(c.id());
        UUID previous = supplier.details().logoImageId();
        supplier.removeLogo();
        suppliers.save(supplier);
        logos.requestDelete(previous);
    }

    private Supplier require(UUID id) {
        return suppliers.findById(id).orElseThrow(() -> new SupplierException.SupplierNotFound(id));
    }
}
