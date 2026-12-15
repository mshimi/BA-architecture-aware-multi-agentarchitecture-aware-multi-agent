package com.example.demo.getyourguide.internal.application.usecases;
import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.mockito.Mockito.*;
import static org.assertj.core.api.Assertions.*;
class RefreshInventoryRangeHandlerTest {
    final InventoryAdminUseCase inventory=mock(InventoryAdminUseCase.class);
    final PrepareSharedAvailability preparation=mock(PrepareSharedAvailability.class);
    final RefreshInventoryRangeHandler handler=new RefreshInventoryRangeHandler(inventory,preparation);
    final LocalDate from=LocalDate.of(2026,9,14);
    RefreshInventoryRangeUseCase.Command command(LocalDate to){return new RefreshInventoryRangeUseCase.Command(new UseCaseContract.AdminContext(ChannelEnvironment.SANDBOX,UUID.randomUUID(),Optional.of("range")),UUID.randomUUID(),from,to);}
    @Test void invalidRangesDoNoWork(){assertThatThrownBy(()->handler.execute(command(from.minusDays(1)))).isInstanceOf(IllegalArgumentException.class);assertThatThrownBy(()->handler.execute(command(from.plusDays(120)))).isInstanceOf(IllegalArgumentException.class);verifyNoInteractions(inventory,preparation);}
    @Test void eachFailedDateIsReportedWithoutStoppingTheRange(){when(inventory.refresh(any())).thenThrow(new IllegalStateException("Source unavailable"));var result=handler.execute(command(from.plusDays(2)));assertThat(result.days()).hasSize(3).allSatisfy(day->assertThat(day.error()).isEqualTo("Source unavailable"));verify(inventory,times(3)).refresh(any());}
}
