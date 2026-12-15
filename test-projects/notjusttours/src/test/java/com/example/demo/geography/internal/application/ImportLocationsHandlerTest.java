package com.example.demo.geography.internal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.demo.geography.GeographyException;
import com.example.demo.geography.ImportLocationsUseCase.Command;
import com.example.demo.geography.ImportLocationsUseCase.Result;
import com.example.demo.geography.ImportLocationsUseCase.Row;
import com.example.demo.geography.ImportLocationsUseCase.Status;
import com.example.demo.geography.LocationType;
import com.example.demo.geography.internal.domain.area.Area;
import com.example.demo.geography.internal.domain.area.AreaRepository;
import com.example.demo.geography.internal.domain.location.Location;
import com.example.demo.geography.internal.domain.location.LocationRepository;
import com.example.demo.language.Language;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ImportLocationsHandlerTest {

    @Mock
    LocationRepository locations;

    @Mock
    AreaRepository areas;

    private final UUID areaId = UUID.randomUUID();

    private ImportLocationsHandler handler() {
        return new ImportLocationsHandler(locations, areas);
    }

    private void areaExists() {
        when(areas.findById(areaId)).thenReturn(Optional.of(org.mockito.Mockito.mock(Area.class)));
    }

    private static Row row(int n, String english, LocationType type) {
        return new Row(n, new Translated<>(Map.of(Language.ENGLISH, english)), type, null, null, null, null);
    }

    @Test
    void throwsWhenAreaNotFound() {
        when(areas.findById(areaId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> handler().importLocations(new Command(areaId, List.of(), "admin")))
                .isInstanceOf(GeographyException.AreaNotFound.class);

        verify(locations, never()).save(any());
    }

    @Test
    void importsValidRowsAndReportsCreated() {
        areaExists();
        when(locations.existsByAreaIdAndSlug(eq(areaId), any())).thenReturn(false);
        when(locations.save(any())).thenAnswer(inv -> inv.getArgument(0, Location.class));

        Result result = handler().importLocations(new Command(areaId, List.of(
                row(2, "Nile Palace Hotel", LocationType.HOTEL),
                row(3, "Cairo Airport", LocationType.AIRPORT)), "admin"));

        assertThat(result.created()).isEqualTo(2);
        assertThat(result.skipped()).isZero();
        assertThat(result.outcomes()).allMatch(o -> o.status() == Status.CREATED);
        assertThat(result.outcomes()).extracting(o -> o.slug())
                .containsExactly("nile-palace-hotel", "cairo-airport");
        verify(locations, times(2)).save(any());
    }

    @Test
    void skipsRowMissingEnglishName() {
        areaExists();

        Row germanOnly = new Row(2, new Translated<>(Map.of(Language.GERMAN, "Nil-Palast")),
                LocationType.HOTEL, null, null, null, null);
        Result result = handler().importLocations(new Command(areaId, List.of(germanOnly), "admin"));

        assertThat(result.created()).isZero();
        assertThat(result.skipped()).isEqualTo(1);
        assertThat(result.outcomes().getFirst().reason()).contains("English name");
        verify(locations, never()).save(any());
    }

    @Test
    void skipsDuplicateSlugAgainstExistingArea() {
        areaExists();
        when(locations.existsByAreaIdAndSlug(areaId, "nile-palace-hotel")).thenReturn(true);

        Result result = handler().importLocations(
                new Command(areaId, List.of(row(2, "Nile Palace Hotel", LocationType.HOTEL)), "admin"));

        assertThat(result.created()).isZero();
        assertThat(result.skipped()).isEqualTo(1);
        assertThat(result.outcomes().getFirst().reason()).contains("duplicate slug");
        verify(locations, never()).save(any());
    }

    @Test
    void skipsDuplicateSlugWithinTheSameBatch() {
        areaExists();
        when(locations.existsByAreaIdAndSlug(eq(areaId), any())).thenReturn(false);
        when(locations.save(any())).thenAnswer(inv -> inv.getArgument(0, Location.class));

        Result result = handler().importLocations(new Command(areaId, List.of(
                row(2, "Nile Palace Hotel", LocationType.HOTEL),
                row(3, "Nile Palace Hotel", LocationType.RESTAURANT)), "admin"));

        assertThat(result.created()).isEqualTo(1);
        assertThat(result.skipped()).isEqualTo(1);
        assertThat(result.outcomes()).filteredOn(o -> o.status() == Status.SKIPPED)
                .allMatch(o -> o.reason().contains("duplicate slug"));
        verify(locations, times(1)).save(any());
    }
}
