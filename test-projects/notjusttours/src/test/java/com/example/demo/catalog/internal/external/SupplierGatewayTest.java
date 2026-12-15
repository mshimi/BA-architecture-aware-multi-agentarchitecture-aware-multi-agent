package com.example.demo.catalog.internal.external;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.example.demo.supplier.ServiceType;
import com.example.demo.supplier.SupplierQueries;
import com.example.demo.supplier.SupplierStatus;
import com.example.demo.supplier.SupplierView;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Pure mapping tests for {@link SupplierGateway}: supplier's view records → catalog-owned
 * {@code SupplierSummaryInfo}/{@code SupplierDetailInfo} (status flattened to a {@link String}), and the
 * excursion-provider gate confining {@link ServiceType}. {@link SupplierQueries} is mocked (no Spring context).
 */
class SupplierGatewayTest {

    private final SupplierQueries suppliers = mock(SupplierQueries.class);
    private final SupplierGateway gateway = new SupplierGateway(suppliers);

    @Test
    void isActiveExcursionSupplierConfinesTheServiceTypeEnum() {
        UUID id = UUID.randomUUID();
        when(suppliers.isActiveSupplierWithService(id, ServiceType.EXCURSIONS)).thenReturn(true);

        assertThat(gateway.isActiveExcursionSupplier(id)).isTrue();
    }

    @Test
    void summaryMapsTheLightBlock() {
        UUID id = UUID.randomUUID();
        UUID logo = UUID.randomUUID();
        when(suppliers.supplierSummary(id)).thenReturn(Optional.of(new SupplierView.Summary(
                id, "acme", "Acme Tours", "AE", logo, SupplierStatus.ACTIVE, true, Set.of(ServiceType.EXCURSIONS))));

        assertThat(gateway.supplierSummary(id))
                .contains(new SupplierGateway.SupplierSummaryInfo(id, "Acme Tours", "AE", logo));
    }

    @Test
    void summariesByIdsMapsEachRow() {
        UUID id = UUID.randomUUID();
        when(suppliers.summariesByIds(List.of(id))).thenReturn(List.of(new SupplierView.Summary(
                id, "acme", "Acme Tours", "AE", null, SupplierStatus.ACTIVE, true, Set.of())));

        assertThat(gateway.summariesByIds(List.of(id)))
                .containsExactly(new SupplierGateway.SupplierSummaryInfo(id, "Acme Tours", "AE", null));
    }

    @Test
    void detailMapsAndFlattensStatusToString() {
        UUID id = UUID.randomUUID();
        UUID logo = UUID.randomUUID();
        SupplierView.Detail detail = new SupplierView.Detail(id, "acme", "Acme Tours", "book@acme.test",
                "owner@acme.test", "+971500000000", "AE", "desc", true, null, null, SupplierStatus.SUSPENDED, null,
                null, Set.of(), List.of(), null, null, null, null, logo, null, null, null);
        when(suppliers.supplier(id)).thenReturn(Optional.of(detail));

        assertThat(gateway.supplier(id)).contains(new SupplierGateway.SupplierDetailInfo(
                id, "acme", "Acme Tours", "AE", logo, "book@acme.test", "+971500000000", "SUSPENDED", true));
    }

    @Test
    void unknownSupplierIsEmpty() {
        UUID id = UUID.randomUUID();
        when(suppliers.supplier(id)).thenReturn(Optional.empty());

        assertThat(gateway.supplier(id)).isEmpty();
    }
}
