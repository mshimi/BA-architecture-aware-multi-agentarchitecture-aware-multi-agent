package com.example.demo.getyourguide.internal.application.usecases;

import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.AdminContext;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.EligibilityReport;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.Failure;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.OccurrenceView;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.ReadinessReport;
import com.example.demo.getyourguide.internal.domain.shared.DateRange;
import com.example.demo.getyourguide.internal.domain.shared.ParticipantConfiguration;
import com.example.demo.shared.domain.Result;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * UC-06 - Inspect readiness and preview a draft or enabled option without reserving.
 *
 * <p>Keep configuration readiness, source/channel eligibility and departure sellability
 * separate. Show each dated start with its offset, prices, cutoff, capacity unit and
 * vacancies, plus reasons for unavailable occurrences. Draft preview is administrator-only
 * and does not expose the draft through the Supplier API. Optional date range and sample
 * participants narrow the preview. An upstream outage is an operational failure, not
 * evidence of zero availability.
 *
 * <p>Full readiness/availability contract only. The dated price-only slice is implemented by
 * PreviewOptionPriceUseCase; it does not establish sales readiness or GYG vacancies.
 * See the module's docs/use-cases.md, UC-06.
 */
public interface PreviewOptionUseCase {

    Result<Response, Failure> execute(Query query);

    /** Optional dates/party request a dated preview in addition to readiness. */
    record Query(AdminContext context, UUID productId, UUID optionId,
                 Optional<DateRange> dates, Optional<ParticipantConfiguration> sampleParticipants) {}

    /** Independent readiness, eligibility and occurrence results. */
    record Response(ReadinessReport readiness, EligibilityReport eligibility,
                    List<OccurrenceView> occurrences) {}
}

