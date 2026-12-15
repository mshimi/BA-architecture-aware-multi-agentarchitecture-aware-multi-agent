# Credit actions

Everything that can happen to a customer's credit, what each one actually does, and what the rest of the
system hears about it. For what the classes and their fields *are*, in plain language, see
[`domain.md`](domain.md); for how this compares with the model it replaced, see
[`before-and-after.md`](before-and-after.md).

**Three things to know before reading the tables.**

1. **Movements are queued, not written.** Every "records" below means the movement was put on the account's
   transient queue. It reaches the database only when the account goes back through
   `CustomerCreditAccountRepository.save(...)`, which drains it in the same transaction that writes the lots.
   An account mutated and left to a dirty-check flush writes lots with no movements behind them — the exact
   drift `ReconcileCreditJob` exists to catch.
2. **Every write is keyed.** The key families are below. They are unique-indexed, so a redelivered event, a
   double-clicked button or a rerun job produces one row rather than two — this is load-bearing, not
   defensive.
3. **Credit publishes almost nothing.** It listens to `cart` and `fulfilment`; the movement log is the
   durable record, and routine traffic raises no event. The ONE thing that leaves the module is
   `CreditEvent.OperatorReviewNeeded` — a call for a human on the two situations the ledger records
   correctly but cannot resolve on its own (`"paid-after-release"`, `"untraceable-refund"`), consumed by
   `adminnotification` into the `PAYMENT_MISMATCH` queue. This consciously ended the old "publishes
   nothing" rule, exactly this narrowly.

Statuses referenced throughout:

| axis | values | question it answers |
|---|---|---|
| `GrantSource` | `CANCELLATION_REFUND` · `GOODWILL` | whose money is it — and therefore whether it expires and whether it can be cashed out |
| `LotState` | `OPEN` · `SUPERSEDED` · `SPENT` · `EXPIRED` · `REFUNDED_OUT` | what became of this piece of money |
| `MovementKind` | `GRANT` · `HOLD` · `RELEASE` · `SPEND` · `REVERSAL` · `EXPIRE` · `REFUND_OUT` | what happened, and which way |
| `CustomerCreditAccountStatus` | `USABLE` · `BLOCKED` | may money be used at all |

The one table everything else follows from:

| | `CANCELLATION_REFUND` | `GOODWILL` |
|---|---|---|
| whose money | the customer's own, coming back | ours, given |
| expires | **never** | yes, from config at the moment of granting |
| can be cashed out | yes | **never** — spendable and nothing else |
| spent | last | first |

`refundable` is **derived** from the source and never stored beside it. Two fields would be two facts that can
disagree, and a lot whose source says gift while its flag says cash is a bug nobody sees until somebody asks
for their money.

Idempotency keys, all unique-indexed:

| key | written by |
|---|---|
| `GRANT:<owedId>` | the card share of a refund |
| `GRANT:<owedId>:goodwill` | a refund's untraceable credit residue, granted as expiring goodwill |
| `GRANT:ADMIN:<commandId>` | an admin goodwill grant — the client mints the id |
| `HOLD:<orderId>:<lotId>` | one line of a checkout hold |
| `RELEASE:<orderId>:<lotId>` | giving that line back |
| `SPEND:<orderId>:<lotId>` | making it final |
| `REVERSE:<owedId>:<lotId>` | one lot's share of a refund coming back |
| `EXPIRE:<lotId>:<yyyy-MM-dd>` | goodwill lapsing |
| `REFUND_OUT:<lotId>` | a lot paid back in money — once in its life |

---

## 1. Money in

| Action | Description | What happens, in order — and what it records |
|---|---|---|
| **Refund what a booking owes**<br>`RefundOwedMoneyUseCase.refund` | The whole settlement of one debt, from `FulfilmentEvent.CustomerOwedMoney`. Not an operator action: it runs from the event, one per service cancelled or reduced. | 1. Return if `GRANT:<owedId>` or any `REVERSE:<owedId>:*` is already recorded — **both**, because a wholly credit-funded refund writes no grant and an untraceable one writes no reversal.<br>2. Load the account, or open one for a customer who has never held credit. **A frozen account still takes it** — a freeze is about what the customer may do with their money, not about whether we admit owing it.<br>3. **The credit part first.** With no `orderId`, or no spend on that order in the refund's own currency, nothing can be traced — log and fall through.<br>4. Cap what comes back at what was actually spent. A refund larger than the spend is upstream arithmetic gone wrong, and reversing it would invent credit out of a cancellation.<br>5. Apportion across the funding spends by what each contributed, last one absorbing the remainder — so half a booking refunded takes half of **each** lot back, never the first lot in full. Which lot it returns to decides whether it can be cashed.<br>6. Convert each share into the lot's own currency **at the rate recorded on the spend**, never today's — the customer put that lot's money in and that money comes back, without an FX gain or loss on a booking they cancelled.<br>7. Cap each lot at what it gave less what has already come back, read from the log, so two cancellations against one order cannot conjure goodwill nobody held.<br>8. `reverseSpend` mints a new lot from the spent one, **keeping its source** — goodwill returns as goodwill, still non-refundable — with a fresh expiry, because the parent's date may already have passed.<br>9. **The card share becomes a new `CANCELLATION_REFUND` lot** (`GRANT:<owedId>`): money charged to a card is the customer's own beyond question — cashable, never expiring.<br>10. **The untraceable credit residue becomes expiring `GOODWILL`** (`GRANT:<owedId>:goodwill`) and publishes `OperatorReviewNeeded("untraceable-refund")`. It was spent as credit but from lots nothing can name — it may have been a gift, and handing it back cashable let goodwill be demanded in cash. Conservative in exactly that direction; a human re-grants it refundable if manual tracing shows it was the customer's own.<br>11. One transaction for all of it. Separate calls would leave a gap in which a failure either doubles the refund or drops part of it.<br>**Records** one `REVERSAL` per funding lot — against the lot that **gave** the money, not the one minted to hold it — and at most two `GRANT`s. The idempotency gate is the `GRANT:<owedId>` **prefix** plus the `REVERSE:<owedId>` prefix, so a refund that wrote only the goodwill grant still reads as settled on redelivery |
| **Grant goodwill**<br>`GrantCreditUseCase.grant` | A person gives a customer credit — an apology, a gesture. The only way a `GOODWILL` lot is ever born. | 1. Return if the key is already recorded, checked before the account is even loaded: a redelivery should cost one indexed read, not a full hydration and a lock round trip.<br>2. **The expiry is computed here and frozen.** Changing the config later never restates credit somebody already holds — a customer promised a year does not lose three months because an operator edited a property.<br>3. The lot refuses a source and expiry that disagree — goodwill without a date, or a refund with one.<br>**Records** `GRANT` |

## 2. Money at checkout

| Action | Description | What happens, in order — and what it records |
|---|---|---|
| **Reserve for an order**<br>`ReserveCreditUseCase.reserve` | Promises up to what the order needs. **The one credit operation that cannot be an event** — checkout needs the figure to work out what to charge and open the payment session, in the same request. | 1. **Already holding? Report that, unchanged.** `InitiatePaymentUseCase` is deliberately safe to call again, and a reloaded payment page must not commit the customer's credit twice.<br>2. No account → zero. Not an error: most customers have none.<br>3. **Throw** `AccountBlocked` if frozen.<br>4. Walk the spendable lots in allocation order: **same currency first** (an FX step is the only one that invents a number), then **goodwill before their own money** (it expires and can never be cashed — spend the cheaper money), then soonest to lapse, then oldest, then by id so it is deterministic.<br>5. A lot in a currency no rate covers today is **skipped, not failed** — the customer pays the rest, and the gap is logged. A missing rate must never stop somebody paying.<br>6. **The checkout figure is exact and the lot figure is rounded into it**, never the reverse: converting each lot and summing lets the total miss what the order needed by a cent.<br>7. **Holds do not split lots.** An abandoned checkout must leave nothing behind but a released hold.<br>8. Holding *less* than asked is a normal outcome, not a failure. What comes back is what was promised; the caller charges the rest.<br>**Records** one `HOLD` per lot, each carrying the converted figure and the rate used |
| **Spend it**<br>`SpendCreditUseCase.spendFor` | The order was paid. Runs from `OrderEvent.Paid`. | 1. Read what the order **actually holds** rather than being told — which is what makes it safe to call for any order, including the ones that used no credit.<br>2. Nothing standing? Check whether it was **released** first, and if so say so loudly: the order expired, the credit went back, the customer may have spent it elsewhere, and only then did the gateway report it paid. Not corrected automatically — but no longer only a warn: it publishes `OperatorReviewNeeded("paid-after-release")` into the admin queue, with the per-currency sums (the old warn printed `null`).<br>3. **This is the only act that splits a lot.** Each promised lot gives up what was taken; the untouched remainder is minted as a new lot the old one names as its follower, and the old row settles at `SUPERSEDED` — or `SPENT` when it was taken to the last unit.<br>4. Holds made against the parent follow the money that is left.<br>5. Not guarded on the account status, and neither is release. **The rule across all six commands: a freeze stops money being *used*, never being *recorded*.** Holding, cashing out and reading a balance refuse; granting, reversing, spending an existing hold and releasing one do not. A hold taken before the freeze belongs to an order that has now been paid, and refusing to settle it would strand the lot held forever.<br>**Records** one `SPEND` per lot, carrying the hold's own converted figure and rate — so the reversal months later can use the rate that actually applied |
| **Give it back**<br>`SpendCreditUseCase.releaseFor` | The order died. Runs from `OrderEvent.Expired`, `Superseded`, `PaymentFailed` and `LatePaymentRefused`. | 1. Takes the **hold movements** rather than re-deriving them: which lot was promised what is a fact already recorded, and recomputing it from the lots as they stand now would give a different answer once the account has moved on.<br>2. The lot is untouched — a hold was never part of its state, so there is nothing to undo but the promise.<br>3. Not guarded on the account status either: refusing to give a hold back would strand the money in a limbo neither the order nor the customer can reach.<br>**Records** one `RELEASE` per lot |

## 3. Money out, and money lapsing

| Action | Description | What happens, in order — and what it records |
|---|---|---|
| **Expire goodwill**<br>`ExpireGoodwillJob` → `expireLotsAt` | Nightly. Lapses gifts whose date has passed. | 1. **Only goodwill.** A cancellation refund is the customer's own money and never expires; the rule lives on `GrantSource`, is enforced by the lot, and is backed by a database check — this job could not lapse a refund if it tried.<br>2. One account per transaction. A batch transaction means one bad account stops every other account being swept, every night, indefinitely.<br>3. **A held lot is left alone.** A checkout is mid-flight against it; if that order then dies, the release puts the lot back and the next sweep takes it. Expiring under a live hold would strand an order with money it was promised and no longer has.<br>4. **Recorded, not merely filtered.** Finance can post the write-back and a statement can say *"€40 expired on 3 August"* instead of the money quietly ceasing to appear.<br>5. **A blocked account is skipped.** The freeze is our act, and while it holds the customer cannot spend a gift to save it from lapsing — taking it anyway would be confiscating money because of a door we shut. The clock also genuinely stops now: unblocking defers every open goodwill lot's expiry by the frozen span (see Block / unblock), so a date that passed *during* the freeze is pushed back out rather than becoming expirable the moment the door opens.<br>6. The reads do not wait for it — `usableCreditAt` already excludes anything past its date, so a job that fails to run understates nobody's balance and over-credits nobody.<br>**Records** `EXPIRE` |
| **Cash out a lot**<br>`AdministerCreditUseCase.cashOut` | Pays one lot back to the customer in money. | 1. **Throw** if `payoutRef` is blank. This records that money moved; it does not move it, so it will not accept a record with nothing behind it.<br>2. **Throw** `PayoutNotVerified` (422) unless `payoutRef` names a payment refund the payment module actually recorded (`payment_refunds`, read through credit's `PaymentsGateway` ACL). The record follows the money — an invented reference used to buy a 200 and a lot marked "paid" with no cash moved. The message tells the operator the remedy: make the payment refund first, then cash out naming the same ref.<br>3. **Throw** `PayoutNotVerified` when the amounts disagree: exactly equal where the refund's currency is the lot's; compared via the refund's stated `actualEur` where the lot is EUR and the charge was not; otherwise let through with a loud log — the lot has no session of its own, so currencies may legitimately differ and only a human can price that.<br>4. **Throw** `NotRefundable` for goodwill. A gift is spendable with us and nothing else, and the refusal belongs on the lot — where the source is — rather than in whichever screen asks.<br>5. **Throw** `LotOverdrawn` if any of it is promised to a live checkout. Money committed to an order is not available to pay back.<br>6. **Throw** `LotNotOpen` on a second attempt — the operator is told the payout has already been made rather than getting a 200 that did nothing.<br>7. The payout reference goes into the movement's reason, so the ledger entry names how the money actually went back.<br>**Records** `REFUND_OUT` |
| **Block / unblock**<br>`AdministerCreditUseCase` | Freezes an account under investigation, and lets it move again. | 1. `usableCreditAt` reads as **nothing spendable** while blocked — the lots are still there and simply cannot be reached.<br>2. Reserving and cashing out refuse; so does the displayed balance, which reads as zero.<br>3. Granting, reversing, spending an existing hold and releasing one all still work. Money owed is recorded whatever the account's status — it simply cannot be reached.<br>4. Goodwill on a frozen account does not lapse while the freeze holds — and the clock now genuinely stops: `blockedAt` stamps when the freeze began, and **unblocking pushes every open, expiring, not-already-lapsed goodwill lot out by the frozen span** (`CreditLot.deferExpiry`, the one sanctioned move against the lot's immutability — we shut the door, so the clock owes the time back). A lot already lapsed before the freeze is not resurrected; accounts frozen before the stamp existed unblock without a shift.<br>5. Both acts are idempotent: freezing a frozen account keeps the original `blockedAt` (re-stamping would shorten what is owed back), unfreezing a usable one does nothing and writes nothing.<br>**Records** a `CreditAccountEvent` (`customer_credit_account_events`: kind `BLOCK`/`UNBLOCK`, who, when, why) in the same transaction — deliberately NOT a movement (a movement names a lot and moves money; a freeze does neither). The UNBLOCK reason also records what the freeze came to ("frozen 34 day(s) — goodwill expiry deferred on 2 lot(s)"). The statement merges these into `entries` with a null amount; the customer's own view gets the `blocked`/`blockedSince` flags but not the rows — the reasons are the operator's notes |

## 4. Proving it

| Action | Description | What happens |
|---|---|---|
| **Reconcile**<br>`ReconcileCreditJob` | Nightly. Asks whether the lots and the movements still agree. | 1. The lots carry the position; the movements are how it got there. Two representations of one truth is exactly the arrangement that drifts silently — a lot written outside the aggregate, a movement that failed to save with its lot, a bug in a split.<br>2. For every lot, replay the movements that name it: every `HOLD` adds, every `RELEASE` and `SPEND` takes back, and the result must be the `held` the lot claims. The amount cannot drift — it is immutable.<br>3. A `SUPERSEDED` lot handed its holds to its follower, so its own log no longer describes it. Skipped.<br>4. **A mismatch is logged with the lot id and never corrected.** A drift means one of two records is wrong and nothing here can know which; rewriting one to match the other destroys the evidence needed to work out what happened.<br>5. Read-only, so it cannot itself become a source of drift. |
| **Read a balance**<br>`UsableCreditPerCustomerUseCase` | What the customer can spend, as one figure. | 1. Per currency first — EUR and EGP are two balances, and adding them needs a rate, which is a fact about today rather than about the money.<br>2. Converted only at the end, and only because the caller asked for one number to print.<br>3. A currency with no rate is **left out** rather than thrown over. This read reaches the order page, and a rate the finance team has not entered yet must not 500 somebody's checkout summary.<br>4. Understating is the safe direction: the figure is for showing, never for promising. What can actually be spent is settled when the money is held. |
| **Read a statement**<br>`CreditStatementReader` | The position and the history, for a customer or an operator. | 1. Balances come from the account as it stands, **not** from replaying the log — replaying agrees when everything is right and disagrees when it is not, and a statement that quietly contradicts the checkout balance is worse than either number alone.<br>2. Two lists: the lots are what is here now, the entries are what happened — including what left no position behind, like an expired gift or a released hold.<br>3. The movement page is bounded at the repository. The log grows for the life of a customer, and nothing on a screen may ask for all of it. |

---

## Events, and who is listening

Credit is a consumer, with **one outbound event**:

| Event | Raised by | Who listens |
|---|---|---|
| `CreditEvent.OperatorReviewNeeded` | `SpendCreditUseCase` (an order paid after its hold was released — reason `"paid-after-release"`) and `RefundOwedMoneyUseCase` (a credit share granted as goodwill because it traced to no lot — reason `"untraceable-refund"`) | `adminnotification`'s `CreditAdminListener`, onto the existing `PAYMENT_MISMATCH` queue — the same "money and records disagree, find the order, decide" job the payment module's unreconciled charges land in |

What it consumes:

| Event | Raised by | What credit does |
|---|---|---|
| `OrderEvent.Paid` | `cart` — `markPaid` and `reconcilePaid` | makes the hold final, splitting the lots it drew on |
| `OrderEvent.Expired` | the stale-order sweep, and cart-item removal | gives the hold back |
| `OrderEvent.Superseded` | a newer checkout over the same items | gives the hold back |
| `OrderEvent.PaymentFailed` | a declined card, a cancelled session | gives the hold back |
| `OrderEvent.LatePaymentRefused` | paid at the gateway after the window closed | gives the hold back — the customer gets no bookings and is owed a refund |
| `FulfilmentEvent.CustomerOwedMoney` | every cancellation, pickup drop, ride cancellation, compensation and downward price change | refunds it, per the first table |

**Release is an event and not a call on purpose.** Five places in cart had to remember to give a hold back and
one of them did not, despite its javadoc claiming it mirrored the others. A release the caller must remember is
a release one caller forgets; here there is nowhere to forget it, because every path that kills an order
already publishes.

**Redeeming moved for the same reason and one more.** It used to run inside the payment listener's
transaction, so a credit failure rolled the whole handler back *after* `markPaid` — the order never saved,
`OrderEvent.Paid` never published, the customer charged with no bookings minted. A credit failure must not be
able to unmake a payment.

## A payout and a checkout at the same time

The question this has to answer: a customer asks for their money back **while** an order of theirs is holding
it. Both succeed and they leave with the goods and the cash.

**As things stand, they cannot.** Not because anybody arbitrates between the two, but because the two claims
meet on the same lot and the lot only honours one:

| order | what stops it |
|---|---|
| hold first, then cash out | `CreditLot.refundOut` refuses while `held` is positive — money promised to an order is not available to pay back |
| cash out first, then hold | the lot is `REFUNDED_OUT`, so it is not spendable and `isSpendableAt` leaves it out of the balance |
| both at once | one account, one `@Version`. The second transaction loses the optimistic lock and is refused |

**Whoever commits first wins, and nothing needs to decide which.** That property is worth more than a priority
rule, because a priority rule has to be right about which claim is more deserving and this does not.

Two things about it are conservative on purpose. A payout refuses if **any** of the lot is held — €1 promised
blocks a €500 payout — and it stays refused until the order is paid or expires. Refusing a payout somebody can
retry beats paying out money an order is about to consume.

### What changes if a refund becomes a *request*

Cash-out today is an operator's act and it is instantaneous, which is why the guards above are enough: there is
no gap between deciding and doing. **A customer-facing "request a refund" that waits for review would open
one** — the customer asks, the money stays spendable, they check out with it, and an operator later approves a
payout on money that is gone. `refundOut` would refuse at that point, correctly, leaving somebody to explain a
refused payout that had already been promised.

The fix is not a new mechanism. **A payout request should take a hold, exactly as a checkout does.** A hold
already means "claimed, not yet settled": it makes the money unspendable (`free()` drops it from the balance),
it makes a second claim on the same lot refuse, it survives restarts, and reconciliation already replays it.
Approving becomes the payout; rejecting or letting it lapse becomes a release. The same two endings an order
has.

Two things it would need:

1. **A claim id that is not an order id.** A movement names an `orderId` today; a payout request is not an
   order, and reusing the column would make the log lie about what the hold was for.
2. **The opposite allocation order.** Checkout spends goodwill first, because it expires and can never be
   cashed. A payout may touch **only** refundable lots — holding goodwill for a payout would freeze money that
   can never be paid out, and the request would sit forever against a lot that must refuse it. The same
   ordering, read from the other end.

---

## What is missing, and known

The five gaps this section used to list were all closed in the 2026-08-10 batch. They stay here as the
record of what was decided, because each closure is a policy as much as a fix:

1. **A freeze pauses the expiry clock** *(was: it did not)*. `blockedAt` records when the freeze began;
   unblocking shifts every open, expiring, not-already-lapsed goodwill lot by the frozen span via
   `CreditLot.deferExpiry` — the one sanctioned move against the lot's documented immutability, because
   the customer could not spend during our freeze and the clock owes them that time back. A lot already
   lapsed before the freeze is not resurrected; legacy freezes with no stamp unblock without a shift.
2. **A freeze has a ledger record** *(was: a log line)*. `CreditAccountEvent`
   (`customer_credit_account_events`) — append-only, kind `BLOCK`/`UNBLOCK`, who, when, why — written in
   the same transaction as the status flip, merged into the statement's entries with a null amount.
   Deliberately not a `CreditMovement`: a movement names a lot and moves money; a freeze does neither.
3. **Cash-out verifies the payment refund** *(was: nothing enforced the ordering)*. The payment module now
   persists every refund (`payment_refunds`, status `COMMANDED` → `CONFIRMED` off Stripe's webhook echo);
   `cashOut` refuses with `PayoutNotVerified` (422) unless `payoutRef` names one, and checks the amounts
   agree. The record follows the money, enforced rather than hoped.
4. **Paid-after-release has an ops queue** *(was: a warn nobody watched)*. The (also fixed — it summed a
   column releases never carry, so it always printed `null`) warning now publishes
   `OperatorReviewNeeded("paid-after-release")`, which lands in the admin `PAYMENT_MISMATCH` queue.
5. **An untraceable credit refund lands as goodwill, not cash** *(was: cash)*. The card share of a refund
   is still `CANCELLATION_REFUND`; the credit share that traces to no lot becomes expiring `GOODWILL`
   (`GRANT:<owedId>:goodwill`) plus `OperatorReviewNeeded("untraceable-refund")`. Conservative in exactly
   the direction the old fallback failed — a gift can no longer become demandable cash on its own — and a
   human re-grants it refundable where tracing shows it was the customer's own money.

### Fixed, and worth knowing why it was here

**A failed listener used to be lost outright.** Spring Modulith records a failed handler in
`event_publication` and, left alone, resubmits nothing —
`republish-outstanding-events-on-restart` defaults to `false` and the staleness monitor only marks in-flight
rows failed. Every javadoc in this module claiming a handler may throw because the event "is retried rather
than lost" was describing something that did not happen.

It mattered here more than elsewhere because **this module loses races on purpose**. The `@Version` on the
account exists so two checkouts cannot both spend the last €10; one account per customer is a unique
constraint. Both work by failing one of the two transactions — which is correct when the loser retries and
catastrophic when it does not. Cancelling a two-ride transfer publishes one refund event per ride, the
handlers run concurrently, one hits the lock, and that ride's refund was simply gone.

`EventPublicationRetry` now resubmits failed publications once they have been failing for two minutes, and
`republish-outstanding-events-on-restart` is on for the process that was not up to see it. The idempotency
keys are what make that safe, and this is the case they were written for.
