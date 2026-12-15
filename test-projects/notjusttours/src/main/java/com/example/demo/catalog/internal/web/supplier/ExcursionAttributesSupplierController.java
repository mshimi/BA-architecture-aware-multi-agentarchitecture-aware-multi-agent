package com.example.demo.catalog.internal.web.supplier;

import com.example.demo.catalog.internal.application.usecases.excursion.attributes.AddGuideLanguageUseCase;
import com.example.demo.catalog.internal.application.usecases.excursion.attributes.ChangeTypeUseCase;
import com.example.demo.catalog.internal.application.usecases.excursion.attributes.RemoveGuideLanguageUseCase;
import com.example.demo.catalog.internal.application.usecases.excursion.attributes.SetChildAdmissionUseCase;
import com.example.demo.catalog.internal.application.usecases.excursion.attributes.SetCityUseCase;
import com.example.demo.catalog.internal.application.usecases.excursion.attributes.SetConfirmationModeUseCase;
import com.example.demo.catalog.internal.application.usecases.excursion.attributes.SetDurationUseCase;
import com.example.demo.catalog.internal.application.usecases.excursion.attributes.SetGuideLanguagesUseCase;
import com.example.demo.catalog.internal.application.usecases.excursion.attributes.SetLimitedUseCase;
import com.example.demo.catalog.internal.application.usecases.excursion.attributes.SetPaxRangeUseCase;
import com.example.demo.catalog.internal.application.usecases.excursion.attributes.SetSupplierExcursionNameUseCase;
import com.example.demo.catalog.internal.web.ExcursionEdits;
import com.example.demo.catalog.internal.web.inputs.ChangeTypeRequest;
import com.example.demo.catalog.internal.web.inputs.ChildAdmissionInput;
import com.example.demo.catalog.internal.web.inputs.ConfirmationModeRequest;
import com.example.demo.catalog.internal.web.inputs.DurationInput;
import com.example.demo.catalog.internal.web.inputs.GuideLanguagesRequest;
import com.example.demo.catalog.internal.web.inputs.LimitedRequest;
import com.example.demo.catalog.internal.web.inputs.PaxRangeInput;
import com.example.demo.catalog.internal.web.inputs.SetCityRequest;
import com.example.demo.catalog.internal.web.inputs.SupplierExcursionNameRequest;
import com.example.demo.language.Language;
import com.example.demo.security.CurrentSupplier;
import com.example.demo.security.UserRole;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Supplier API for the meta / logistics / constraints of the caller's own excursion
 * ({@code /api/supplier/excursions/{id}}; ROLE_SUPPLIER). Scoped to {@link CurrentSupplier} (foreign excursion
 * → {@code 404}).
 */
@RestController
@RequestMapping("/api/supplier/excursions/{id}")
class ExcursionAttributesSupplierController {

    private final ChangeTypeUseCase changeType;
    private final SetCityUseCase setCity;
    private final SetSupplierExcursionNameUseCase setSupplierName;
    private final SetLimitedUseCase setLimited;
    private final SetConfirmationModeUseCase setConfirmationMode;
    private final SetPaxRangeUseCase setPaxRange;
    private final SetDurationUseCase setDuration;
    private final SetChildAdmissionUseCase setChildAdmission;
    private final AddGuideLanguageUseCase addGuideLanguage;
    private final RemoveGuideLanguageUseCase removeGuideLanguage;
    private final SetGuideLanguagesUseCase setGuideLanguages;

    ExcursionAttributesSupplierController(
            ChangeTypeUseCase changeType, SetCityUseCase setCity, SetSupplierExcursionNameUseCase setSupplierName,
            SetLimitedUseCase setLimited, SetConfirmationModeUseCase setConfirmationMode,
            SetPaxRangeUseCase setPaxRange, SetDurationUseCase setDuration,
            SetChildAdmissionUseCase setChildAdmission, AddGuideLanguageUseCase addGuideLanguage,
            RemoveGuideLanguageUseCase removeGuideLanguage, SetGuideLanguagesUseCase setGuideLanguages) {
        this.changeType = changeType;
        this.setCity = setCity;
        this.setSupplierName = setSupplierName;
        this.setLimited = setLimited;
        this.setConfirmationMode = setConfirmationMode;
        this.setPaxRange = setPaxRange;
        this.setDuration = setDuration;
        this.setChildAdmission = setChildAdmission;
        this.addGuideLanguage = addGuideLanguage;
        this.removeGuideLanguage = removeGuideLanguage;
        this.setGuideLanguages = setGuideLanguages;
    }

    @PatchMapping("/type")
    ResponseEntity<Void> type(
            @PathVariable UUID id, @Valid @RequestBody ChangeTypeRequest request,
            @CurrentSupplier UserRole.SupplierRole supplier) {
        return ExcursionEdits.noContent(changeType.execute(
                new ChangeTypeUseCase.Command(id, supplier.supplierId(), request.type())));
    }

    @PatchMapping("/city")
    ResponseEntity<Void> city(
            @PathVariable UUID id, @RequestBody SetCityRequest request,
            @CurrentSupplier UserRole.SupplierRole supplier) {
        return ExcursionEdits.noContent(setCity.execute(
                new SetCityUseCase.Command(id, supplier.supplierId(), request.cityId())));
    }

    @PatchMapping("/supplier-name")
    ResponseEntity<Void> supplierName(
            @PathVariable UUID id, @Valid @RequestBody SupplierExcursionNameRequest request,
            @CurrentSupplier UserRole.SupplierRole supplier) {
        return ExcursionEdits.noContent(setSupplierName.execute(
                new SetSupplierExcursionNameUseCase.Command(id, supplier.supplierId(), request.name())));
    }

    @PatchMapping("/limited")
    ResponseEntity<Void> limited(
            @PathVariable UUID id, @Valid @RequestBody LimitedRequest request,
            @CurrentSupplier UserRole.SupplierRole supplier) {
        return ExcursionEdits.noContent(setLimited.execute(
                new SetLimitedUseCase.Command(id, supplier.supplierId(), request.limited())));
    }

    @PatchMapping("/confirmation-mode")
    ResponseEntity<Void> confirmationMode(
            @PathVariable UUID id, @Valid @RequestBody ConfirmationModeRequest request,
            @CurrentSupplier UserRole.SupplierRole supplier) {
        return ExcursionEdits.noContent(setConfirmationMode.execute(
                new SetConfirmationModeUseCase.Command(id, supplier.supplierId(), request.mode())));
    }

    @PatchMapping("/pax-range")
    ResponseEntity<Void> paxRange(
            @PathVariable UUID id, @Valid @RequestBody PaxRangeInput request,
            @CurrentSupplier UserRole.SupplierRole supplier) {
        return ExcursionEdits.noContent(setPaxRange.execute(
                new SetPaxRangeUseCase.Command(id, supplier.supplierId(), ExcursionEdits.toPaxRange(request))));
    }

    @PatchMapping("/duration")
    ResponseEntity<Void> duration(
            @PathVariable UUID id, @Valid @RequestBody DurationInput request,
            @CurrentSupplier UserRole.SupplierRole supplier) {
        return ExcursionEdits.noContent(setDuration.execute(
                new SetDurationUseCase.Command(id, supplier.supplierId(), ExcursionEdits.toDuration(request))));
    }

    @PatchMapping("/child-admission")
    ResponseEntity<Void> childAdmission(
            @PathVariable UUID id, @Valid @RequestBody ChildAdmissionInput request,
            @CurrentSupplier UserRole.SupplierRole supplier) {
        return ExcursionEdits.noContent(setChildAdmission.execute(new SetChildAdmissionUseCase.Command(
                id, supplier.supplierId(), ExcursionEdits.toChildAdmission(request))));
    }

    @PutMapping("/guide-languages")
    ResponseEntity<Void> setLanguages(
            @PathVariable UUID id, @Valid @RequestBody GuideLanguagesRequest request,
            @CurrentSupplier UserRole.SupplierRole supplier) {
        return ExcursionEdits.noContent(setGuideLanguages.execute(
                new SetGuideLanguagesUseCase.Command(id, supplier.supplierId(), request.languages())));
    }

    @PutMapping("/guide-languages/{language}")
    ResponseEntity<Void> addLanguage(
            @PathVariable UUID id, @PathVariable Language language, @CurrentSupplier UserRole.SupplierRole supplier) {
        return ExcursionEdits.noContent(addGuideLanguage.execute(
                new AddGuideLanguageUseCase.Command(id, supplier.supplierId(), language)));
    }

    @DeleteMapping("/guide-languages/{language}")
    ResponseEntity<Void> removeLanguage(
            @PathVariable UUID id, @PathVariable Language language, @CurrentSupplier UserRole.SupplierRole supplier) {
        return ExcursionEdits.noContent(removeGuideLanguage.execute(
                new RemoveGuideLanguageUseCase.Command(id, supplier.supplierId(), language)));
    }
}
