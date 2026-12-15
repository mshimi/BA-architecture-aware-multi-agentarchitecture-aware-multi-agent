package com.example.demo.getyourguide.internal.application.ports;
import com.example.demo.getyourguide.internal.domain.product.*;
import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import java.util.List;
/** Read-only keyset projection of saved options. Does not apply business eligibility. */
public interface SupplierOptionCandidates {
    List<Candidate> after(ChannelEnvironment environment,String supplierIdExclusive,int limit);
    record Candidate(GygProduct.State product,GygOption.State option) {}
}
