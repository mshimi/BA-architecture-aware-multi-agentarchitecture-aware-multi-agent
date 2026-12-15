package com.example.demo.cart.internal.cart.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.cart.internal.cart.domain.ExcursionCartItem;
import com.example.demo.cart.internal.order.application.AnswerBookingRequestUseCase;
import com.example.demo.cart.internal.order.application.CheckoutCartUseCase;
import com.example.demo.cart.internal.order.application.SubmitBookingRequestUseCase;
import com.example.demo.cart.internal.order.domain.OrderRepository;
import com.example.demo.cart.internal.shared.OwnerType;
import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import com.example.demo.catalog.internal.domain.excursion.transfer.TransferRequirement;
import com.example.demo.shared.cron.CronJob;
import com.example.demo.shared.domain.money.Currency;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.annotation.Transactional;

/**
 * The approaching-deadline reminder (§6.5): the sweep stamps an unanswered request exactly once, an
 * answered request never, and a request whose deadline is still far off stays out of the work list. The
 * property is widened to 48h here so the default 24h answer window falls INSIDE the reminder threshold —
 * with the production 6h value nothing would qualify until 18 hours had actually passed.
 */
@TestPropertySource(properties = "app.cart.request-reminder-hours=48")
class DeadlineReminderIntegrationTest extends CartPricingFixtures {

    @Autowired
    CheckoutCartUseCase checkout;

    @Autowired
    SubmitBookingRequestUseCase submit;

    @Autowired
    AnswerBookingRequestUseCase answer;

    @Autowired
    OrderRepository orders;

    @Autowired
    @Qualifier("remindApproachingDeadlinesJob")
    CronJob remindJob;

    private final UUID customer = UUID.randomUUID();

    private UUID submittedRequest(String title) {
        UUID id = seedExcursion(title, ExcursionType.SHARED, TransferRequirement.OPTIONAL, null);
        openDailySchedule(id);
        adultRule(id, "50.00");
        attachCancellation(id);
        markOnRequest(id);
        makeLive(id);
        ExcursionCartItem item = addAndLoadItem(
                command(customer, OwnerType.CUSTOMER, slug(title), DEPARTURE, SLOT, null, 1, List.of()));
        UUID orderId = checkout.execute(
                        new CheckoutCartUseCase.Command(customer, List.of(item.id()), Currency.EUR))
                .primary().orderId();
        submit.execute(orderId, customer);
        em.flush();
        return orderId;
    }

    @Test
    @Transactional
    void remindsAnUnansweredRequestExactlyOnce() {
        UUID orderId = submittedRequest("Remind Once");

        remindJob.run();
        em.flush();
        Instant firstStamp = orders.findById(orderId).orElseThrow().deadlineReminderSentAt();
        assertThat(firstStamp).isNotNull();

        // The second sweep finds nothing: the marker keeps the order out of the work list, and the
        // aggregate guard would no-op even on a direct re-encounter.
        remindJob.run();
        em.flush();
        assertThat(orders.findById(orderId).orElseThrow().deadlineReminderSentAt()).isEqualTo(firstStamp);
    }

    @Test
    @Transactional
    void anAnsweredRequestIsNeverReminded() {
        UUID orderId = submittedRequest("Remind Answered");
        answer.accept(orderId, 48, null, "ops@example.com");
        em.flush();

        remindJob.run();
        em.flush();
        assertThat(orders.findById(orderId).orElseThrow().deadlineReminderSentAt()).isNull();
    }

    @Test
    @Transactional
    void aDeadlineStillFarOffStaysOutOfTheWorkList() {
        UUID orderId = submittedRequest("Remind Later");

        // The production shape of the query: a 6h threshold against the 24h answer window — not yet.
        assertThat(orders.findDeadlineApproaching(Instant.now().plus(6, ChronoUnit.HOURS)))
                .noneMatch(order -> order.id().equals(orderId));
        // But the widened threshold this class runs the job with does include it.
        assertThat(orders.findDeadlineApproaching(Instant.now().plus(48, ChronoUnit.HOURS)))
                .anyMatch(order -> order.id().equals(orderId));
    }
}
