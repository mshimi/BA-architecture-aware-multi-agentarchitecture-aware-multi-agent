package com.example.demo.getyourguide.internal.infrastructure.persistence;
import com.example.demo.getyourguide.internal.application.usecases.*;
import com.example.demo.getyourguide.internal.config.GygProperties;
import com.example.demo.getyourguide.internal.external.GygSupplierApiClient;
import com.example.demo.getyourguide.internal.external.GygSupplierApiClient.GygClientException;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import static org.mockito.Mockito.*;
import static org.assertj.core.api.Assertions.assertThat;
import static com.example.demo.getyourguide.internal.infrastructure.persistence.SavedReservationFlowTest.*;
class AvailabilityPushFlowTest {
    SavedReservationFlowTest f;JdbcTemplate jdbc;GygSupplierApiClient client;GygPushAvailabilityJob job;
    @BeforeAll static void database(){SavedReservationFlowTest.database();new ResourceDatabasePopulator(new ClassPathResource("db/migration/V34__gyg_availability_delivery.sql")).execute(ds);}
    @AfterAll static void close(){SavedReservationFlowTest.close();}
    @BeforeEach void setup(){
        f=new SavedReservationFlowTest();f.setup();jdbc=new JdbcTemplate(ds);
        jdbc.update("delete from gyg_inventory_changes");jdbc.update("delete from gyg_availability_pushes");jdbc.update("delete from gyg_push_requests");
        client=mock(GygSupplierApiClient.class);job=worker(true,900,500);
    }
    GygPushAvailabilityJob worker(boolean enabled,int budget,int cap){
        var ledger=new JdbcAvailabilityPushLedger(new JdbcAggregateStore(ds));
        var properties=new GygProperties(null,null,null,null,null,null,new GygProperties.Push(enabled,budget),null,null,null);
        return new GygPushAvailabilityJob(new AvailabilityPushPlanner(ledger,f.products,f.pools,f.availability,f.manager,f.clock,365),
            new AvailabilityPushSender(ledger,new com.example.demo.getyourguide.internal.external.HttpAvailabilityPushSink(client),properties,f.manager,f.clock,cap));
    }
    void change(){f.tx.executeWithoutResult(s->f.journal.record(ENV,f.pool.snapshot().id(),DATE));}
    int pending(){return jdbc.queryForObject("select count(*) from gyg_availability_pushes where pending",Integer.class);}
    @Test void reserveUpdatesBothSiblingsAndIdenticalReplanStaysQuiet(){
        f.hold(f.command(0,AM,"push-hold",f.party(2,0)));job.run();
        verify(client,times(2)).notifyAvailabilityUpdate(anyString(),argThat(slots->slots.size()==2&&slots.stream().allMatch(s->s.vacancies()==8&&!s.retailPrices().isEmpty())));
        assertThat(pending()).isZero();change();job.run();verifyNoMoreInteractions(client);
    }
    @Test void vanishedDeparturesAreExplicitlyClosed(){
        change();job.run();clearInvocations(client);
        jdbc.update("delete from gyg_option_departures where supplier_product_id=?",f.options.getFirst().supplierProductId().value());change();job.run();
        verify(client).notifyAvailabilityUpdate(eq(f.options.getFirst().supplierProductId().value()),argThat(slots->slots.stream().allMatch(s->s.vacancies()==0)));
    }
    @Test void disabledDeliveryLeavesDesiredRowsPending(){change();worker(false,900,500).run();assertThat(pending()).isEqualTo(4);verifyNoInteractions(client);}
    @Test void rateLimitDefersAndStopsTheRun(){change();doThrow(new GygClientException(429,null,"slow down")).when(client).notifyAvailabilityUpdate(anyString(),anyList());job.run();verify(client).notifyAvailabilityUpdate(anyString(),anyList());assertThat(pending()).isEqualTo(4);assertThat(jdbc.queryForObject("select count(*) from gyg_availability_pushes where last_error='429' and next_attempt_at>updated_at",Integer.class)).isEqualTo(2);}
    @Test void invalidProductWaitsForANewChange(){change();doThrow(new GygClientException(400,"INVALID_PRODUCT","not linked")).when(client).notifyAvailabilityUpdate(anyString(),anyList());job.run();assertThat(pending()).isZero();clearInvocations(client);job.run();verifyNoInteractions(client);change();job.plan();assertThat(pending()).isEqualTo(4);}
    @Test void transientFailureBacksOffAndSlotBudgetIsBounded(){change();doThrow(new GygClientException(500,null,"down")).when(client).notifyAvailabilityUpdate(anyString(),anyList());worker(true,10,1).run();verify(client).notifyAvailabilityUpdate(anyString(),argThat(slots->slots.size()==1));assertThat(jdbc.queryForObject("select count(*) from gyg_availability_pushes where attempts=1 and last_error='500'",Integer.class)).isEqualTo(1);}
}
