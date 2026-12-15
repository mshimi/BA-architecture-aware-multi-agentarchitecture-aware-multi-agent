package com.example.demo.getyourguide.internal.infrastructure.persistence;
import com.example.demo.getyourguide.internal.application.usecases.*;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.*;
import com.example.demo.getyourguide.internal.domain.reservation.ReservationState;
import java.util.*;
import org.junit.jupiter.api.*;
import static org.assertj.core.api.Assertions.assertThat;
import static com.example.demo.getyourguide.internal.infrastructure.persistence.SavedReservationFlowTest.*;
class GygReservationExpiryFlowTest {
    SavedReservationFlowTest f;
    @BeforeAll static void database(){SavedReservationFlowTest.database();}
    @AfterAll static void close(){SavedReservationFlowTest.close();}
    @BeforeEach void setup(){f=new SavedReservationFlowTest();f.setup();}
    @Test void expiresSharedHoldsAndSecondRunIsNoop(){
        var hold=f.hold(f.command(0,AM,"expiry-test",f.party(2,0)));
        var expiry=new ReservationExpiryHandler(f.reservations,f.pools,f.claims,f.clock,f.manager);
        var command=new ExpireHoldsUseCase.Command(ENV,new PageRequest(100,Optional.empty()));
        assertThat(expiry.execute(command).getSuccess().orElseThrow().holds()).isEmpty();
        f.clock.now=NOW.plusSeconds(3601);
        assertThat(expiry.execute(command).getSuccess().orElseThrow().holds()).hasSize(1);
        assertThat(f.reservations.findByReference(ENV,hold.reference()).orElseThrow().snapshot().state()).isEqualTo(ReservationState.EXPIRED);
        assertThat(expiry.execute(command).getSuccess().orElseThrow().holds()).isEmpty();assertThat(f.available(1,AM)).isEqualTo(10);
    }
    @Test void fullBatchExposesContinuation(){
        f.hold(f.command(0,AM,"expiry-one",f.party(1,0)));f.hold(f.command(1,AM,"expiry-two",f.party(1,0)));f.clock.now=NOW.plusSeconds(3601);
        var expiry=new ReservationExpiryHandler(f.reservations,f.pools,f.claims,f.clock,f.manager);
        var command=new ExpireHoldsUseCase.Command(ENV,new PageRequest(1,Optional.empty()));
        assertThat(expiry.execute(command).getSuccess().orElseThrow().nextCursor()).contains("more");
        assertThat(expiry.execute(command).getSuccess().orElseThrow().holds()).hasSize(1);
        assertThat(expiry.execute(command).getSuccess().orElseThrow().nextCursor()).isEmpty();
    }
}
