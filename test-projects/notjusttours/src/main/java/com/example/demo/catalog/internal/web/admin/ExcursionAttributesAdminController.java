package com.example.demo.catalog.internal.web.admin;

import com.example.demo.catalog.internal.application.usecases.excursion.attributes.AddGuideLanguageUseCase;
import com.example.demo.catalog.internal.application.usecases.excursion.attributes.ChangeCurrencyUseCase;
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
import com.example.demo.catalog.internal.application.usecases.excursion.attributes.SetZoneOverrideUseCase;
import com.example.demo.catalog.internal.web.ExcursionEdits;
import com.example.demo.catalog.internal.web.inputs.ChangeCurrencyRequest;
import com.example.demo.catalog.internal.web.inputs.ChangeTypeRequest;
import com.example.demo.catalog.internal.web.inputs.ChildAdmissionInput;
import com.example.demo.catalog.internal.web.inputs.ConfirmationModeRequest;
import com.example.demo.catalog.internal.web.inputs.DurationInput;
import com.example.demo.catalog.internal.web.inputs.GuideLanguagesRequest;
import com.example.demo.catalog.internal.web.inputs.LimitedRequest;
import com.example.demo.catalog.internal.web.inputs.PaxRangeInput;
import com.example.demo.catalog.internal.web.inputs.SetCityRequest;
import com.example.demo.catalog.internal.web.inputs.SetZoneOverrideRequest;
import com.example.demo.catalog.internal.web.inputs.SupplierExcursionNameRequest;
import com.example.demo.language.Language;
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
 * Admin API for an excursion's meta / logistics / constraints ({@code /api/admin/excursions/{id}}; ROLE_ADMIN):
 * type, city (validated), time-zone override, supplier-given name, limited flag, party-size range, duration,
 * child admission and guide languages. Domain failures are mapped by {@code ExcursionExceptionAdvice}.
 *
 * <p>The <strong>time-zone override</strong> has no supplier counterpart on purpose: it moves when this product's
 * lead-time and cancellation deadlines fall, which is not a supplier's decision to make on their own listing.
 */
@RestController
@RequestMapping("/api/admin/excursions/{id}")
class ExcursionAttributesAdminController {

    private final ChangeTypeUseCase changeType;
    private final ChangeCurrencyUseCase changeCurrency;
    private final SetCityUseCase setCity;
    private final SetZoneOverrideUseCase setZoneOverride;
    private final SetSupplierExcursionNameUseCase setSupplierName;
    private final SetLimitedUseCase setLimited;
    private final SetConfirmationModeUseCase setConfirmationMode;
    private final SetPaxRangeUseCase setPaxRange;
    private final SetDurationUseCase setDuration;
    private final SetChildAdmissionUseCase setChildAdmission;
    private final AddGuideLanguageUseCase addGuideLanguage;
    private final RemoveGuideLanguageUseCase removeGuideLanguage;
    private final SetGuideLanguagesUseCase setGuideLanguages;

    ExcursionAttributesAdminController(
            ChangeTypeUseCase changeType, ChangeCurrencyUseCase changeCurrency,
            SetCityUseCase setCity, SetZoneOverrideUseCase setZoneOverride,
            SetSupplierExcursionNameUseCase setSupplierName,
            SetLimitedUseCase setLimited, SetConfirmationModeUseCase setConfirmationMode,
            SetPaxRangeUseCase setPaxRange, SetDurationUseCase setDuration,
            SetChildAdmissionUseCase setChildAdmission, AddGuideLanguageUseCase addGuideLanguage,
            RemoveGuideLanguageUseCase removeGuideLanguage, SetGuideLanguagesUseCase setGuideLanguages) {
        this.changeType = changeType;
        this.changeCurrency = changeCurrency;
        this.setCity = setCity;
        this.setZoneOverride = setZoneOverride;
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
    ResponseEntity<Void> type(@PathVariable UUID id, @Valid @RequestBody ChangeTypeRequest request) {
        return ExcursionEdits.noContent(changeType.execute(new ChangeTypeUseCase.Command(id, null, request.type())));
    }

    /**
     * Change the cost currency — a <strong>destructive cascade</strong>, not a re-denomination: transfer area
     * rules are cleared, every price rule is retired and every offer withdrawn (all were priced in the old
     * currency), and the excursion must be re-priced from scratch. 409 while travellers hold seats.
     */
    @PatchMapping("/currency")
    ResponseEntity<Void> currency(@PathVariable UUID id, @Valid @RequestBody ChangeCurrencyRequest request) {
        return ExcursionEdits.noContent(
                changeCurrency.execute(new ChangeCurrencyUseCase.Command(id, null, request.currency())));
    }

    @PatchMapping("/city")
    ResponseEntity<Void> city(@PathVariable UUID id, @RequestBody SetCityRequest request) {
        return ExcursionEdits.noContent(setCity.execute(new SetCityUseCase.Command(id, null, request.cityId())));
    }

    /**
     * Set or clear the excursion's time-zone override. A {@code null} / blank {@code zoneId} clears it, returning
     * the excursion to its city's zone — which is the normal state.
     */
    @PatchMapping("/zone")
    ResponseEntity<Void> zone(@PathVariable UUID id, @RequestBody SetZoneOverrideRequest request) {
        return ExcursionEdits.noContent(
                setZoneOverride.execute(new SetZoneOverrideUseCase.Command(id, null, request.zoneId())));
    }

    @PatchMapping("/supplier-name")
    ResponseEntity<Void> supplierName(@PathVariable UUID id, @Valid @RequestBody SupplierExcursionNameRequest request) {
        return ExcursionEdits.noContent(setSupplierName.execute(
                new SetSupplierExcursionNameUseCase.Command(id, null, request.name())));
    }

    @PatchMapping("/limited")
    ResponseEntity<Void> limited(@PathVariable UUID id, @Valid @RequestBody LimitedRequest request) {
        return ExcursionEdits.noContent(setLimited.execute(new SetLimitedUseCase.Command(id, null, request.limited())));
    }

    @PatchMapping("/confirmation-mode")
    ResponseEntity<Void> confirmationMode(@PathVariable UUID id, @Valid @RequestBody ConfirmationModeRequest request) {
        return ExcursionEdits.noContent(setConfirmationMode.execute(
                new SetConfirmationModeUseCase.Command(id, null, request.mode())));
    }

    @PatchMapping("/pax-range")
    ResponseEntity<Void> paxRange(@PathVariable UUID id, @Valid @RequestBody PaxRangeInput request) {
        return ExcursionEdits.noContent(setPaxRange.execute(
                new SetPaxRangeUseCase.Command(id, null, ExcursionEdits.toPaxRange(request))));
    }

    @PatchMapping("/duration")
    ResponseEntity<Void> duration(@PathVariable UUID id, @Valid @RequestBody DurationInput request) {
        return ExcursionEdits.noContent(setDuration.execute(
                new SetDurationUseCase.Command(id, null, ExcursionEdits.toDuration(request))));
    }

    @PatchMapping("/child-admission")
    ResponseEntity<Void> childAdmission(@PathVariable UUID id, @Valid @RequestBody ChildAdmissionInput request) {
        return ExcursionEdits.noContent(setChildAdmission.execute(
                new SetChildAdmissionUseCase.Command(id, null, ExcursionEdits.toChildAdmission(request))));
    }

    @PutMapping("/guide-languages")
    ResponseEntity<Void> setLanguages(@PathVariable UUID id, @Valid @RequestBody GuideLanguagesRequest request) {
        return ExcursionEdits.noContent(setGuideLanguages.execute(
                new SetGuideLanguagesUseCase.Command(id, null, request.languages())));
    }

    @PutMapping("/guide-languages/{language}")
    ResponseEntity<Void> addLanguage(@PathVariable UUID id, @PathVariable Language language) {
        return ExcursionEdits.noContent(addGuideLanguage.execute(new AddGuideLanguageUseCase.Command(id, null, language)));
    }

    @DeleteMapping("/guide-languages/{language}")
    ResponseEntity<Void> removeLanguage(@PathVariable UUID id, @PathVariable Language language) {
        return ExcursionEdits.noContent(removeGuideLanguage.execute(
                new RemoveGuideLanguageUseCase.Command(id, null, language)));
    }
}
