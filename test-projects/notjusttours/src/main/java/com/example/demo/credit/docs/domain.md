# The credit domain, in plain words

This explains every class in `credit/internal/domain` and every field inside it. No prior knowledge needed.

For what each action *does*, see [`actions.md`](actions.md). For how this compares with the grants-and-usages
model it replaced — including what that one did better — see [`before-and-after.md`](before-and-after.md).

## The whole idea in one picture

Think of a customer's store credit as **a wallet full of gift vouchers**.

- Each voucher has an amount printed on it, and it came from somewhere: either **we gave it as a present**, or
  **it is the customer's own money coming back** after they cancelled something.
- **You cannot tear a voucher in half.** If a customer has a €50 voucher and spends €30, we take the whole
  voucher back, mark it "used", and print a new €20 voucher for the change. That new voucher remembers which
  one it came from.
- Beside the wallet there is a **receipt roll**. Every single thing that ever happens to a voucher gets
  printed on it, and nothing on the roll can ever be crossed out or edited. If we make a mistake, we print a
  new line that corrects it. The old line stays.

In code:

| The idea | The class |
|---|---|
| the wallet | `CustomerCreditAccount` |
| one voucher | `CreditLot` |
| one line on the receipt roll | `CreditMovement` |

Everything else in the folder is a small helper: a list of allowed values, a bag of exchange rates, or a way
of saying "no, you cannot do that".

**Why vouchers and not just one number?** Because a single balance cannot answer the questions that matter. Is
this money a present (which we can take back when it expires, and which the customer can never demand in cash)
or is it their own money (which we can never take back, and which they can ask for in cash any time)? Two
customers with "€50" can be in completely different positions, and one number cannot tell you which.

---

# 1. `CustomerCreditAccount` — the wallet

One per customer. It is the **only** way money moves: nothing outside reaches in and edits a voucher directly.

Its other job is to be the thing two people bump into. If a customer opens checkout on their phone and their
laptop at the same time, both trying to spend the last €10, something has to make one of them lose. This class
is that something.

| Field | Plain meaning |
|---|---|
| `id` | The wallet's own id. |
| `version` | A counter the database bumps on every save. If two saves start from the same number, the second one is rejected. **This is what stops the same €10 being spent twice.** The loser gets an error and tries again a moment later. |
| `customerId` | Whose wallet it is. The database refuses a second wallet for the same person — one customer, one wallet, always. |
| `status` | Whether the wallet is usable or frozen. See `CustomerCreditAccountStatus` below. |
| `blockedAt` | When the current freeze began; empty while usable, and on freezes older than the stamp. It is what makes the freeze reversible in *time*, not just in status: unblocking measures the frozen span against it and gives presents that time back on their dates. |
| `lots` | The vouchers. Loaded together with the wallet, because there are only ever a handful. |
| `pending` | **Not stored.** A little outbox of receipt lines waiting to be printed. When the wallet is saved, the repository takes everything from here and writes it in the same breath as the vouchers. Either both land or neither does. |

### What you can ask the wallet to do

| Command | In plain words |
|---|---|
| `open` | Start a wallet for somebody who has none. Free — it holds nothing until money arrives. |
| `grant` | Put a new voucher in. |
| `hold` | Promise some of it to an order somebody is paying for right now. |
| `release` | The order died; un-promise it. |
| `spend` | The order was paid; make the promise final. **This is the only thing that ever splits a voucher.** |
| `reverseSpend` | The booking was cancelled; put the money back on the voucher it came from. |
| `expireLotsAt` | Any present whose date has passed lapses. |
| `refundOut` | Pay one voucher back to the customer as real money. |
| `block` / `unblock` | Freeze the wallet, and unfreeze it. `block(at)` stamps when the freeze began (a second freeze keeps the first stamp — re-stamping would shorten what is owed back). `unblock(at)` measures the frozen span and pushes every open, expiring, not-already-lapsed present's date out by it (`CreditLot.deferExpiry` — the one sanctioned change to a voucher's date, because we shut the door and the clock owes the time back), answering what the freeze came to so the use case can write it on the `UNBLOCK` event. |
| `usableCreditAt` | What can be spent right now. |

**One rule runs through all of them:** a frozen wallet still *takes* money, it just cannot *use* it. Granting,
reversing, settling an existing promise and giving one back all work while frozen. Holding, cashing out and the
displayed balance all refuse. If we freeze a wallet and the customer then cancels a booking, they are still
owed that money and we still write it down — we simply do not let them touch it yet.

### `Hold` and `Hold.Line` — the answer `hold` gives back

| Field | Plain meaning |
|---|---|
| `Hold.total` | How much was promised in total, in the currency the customer is paying in. |
| `Hold.lines` | One entry per voucher that contributed. |
| `Hold.skippedForMissingRate` | Currencies we had to leave out because nobody has entered today's exchange rate. Not an error — the customer just pays that part by card, and somebody gets told about the missing rate. |
| `Line.lotId` | Which voucher. |
| `Line.inLotCurrency` | How much came off it, in the voucher's own currency. |
| `Line.inCheckoutCurrency` | The same money in the currency being paid in. |
| `Line.fxRate` | The rate used, saved forever. If we ever put this money back, we use **this** rate — not today's. Otherwise cancelling a booking would quietly make the customer money, or lose them money, on the exchange rate. |

---

# 2. `CreditLot` — one voucher

A piece of money, in one currency, from one source. **Never partly spent.** It is either whole, or it has been
settled and replaced.

| Field | Plain meaning |
|---|---|
| `id` | The voucher's id. |
| `accountId` | Which wallet it belongs to. Read-only here — the wallet owns that column, and two things writing one column is a mapping the database layer refuses outright. |
| `amount` | What it is worth, and in which currency. **Never changes.** Spending part of it creates a new voucher rather than lowering this number. |
| `source` | Where it came from: a present, or the customer's own money back. This one field decides everything else — see `GrantSource`. |
| `bookingReference` | Which cancelled booking produced it. Empty for a present. |
| `expiresAt` | The date it lapses. Empty means never. **Only presents get a date.** Fixed at the moment of granting, so changing the company's policy later never shortens credit somebody already holds. |
| `grantedBy` | Which member of staff gave it, when a person did. |
| `grantedAt` | When it appeared. |
| `state` | Where it is in its life — see `LotState`. |
| `held` | How much of it is currently promised to checkouts that have not finished. **A running total**, because one voucher can back promises to several orders at once. This is why a voucher can be worth €50 and yet only €20 of it be spendable. |
| `supersededBy` | If this voucher was split, the id of the change voucher that replaced it. Empty otherwise. |
| `derivedFrom` | The voucher this one was printed from — either as change from a split, or as money coming back after a cancellation. Empty on a voucher somebody actually granted. |
| `originLotId` | The very first voucher at the start of the chain. Copied down, never worked out again. |

### Why three links instead of one

They answer three different questions, and one field cannot do all three:

- `supersededBy` — *"this voucher was split; where did the change go?"* Points forward, one answer only.
- `derivedFrom` — *"where did this voucher come from?"* Points backward, and **several vouchers can point at
  the same parent**. That happens when a spend is later reversed: the parent already has a change voucher, and
  now it has a second child carrying the money that came back.
- `originLotId` — *"which original present or refund is this, ultimately, a piece of?"*

**The one thing to remember when writing a report:** a change voucher is *not* money we gave anybody. It is
what was left of money already given. So "how much credit have we handed out?" must only count vouchers where
`derivedFrom` is empty. Counting them all would double-count every split.

### Derived, not stored

`refundable` — whether the customer can ask for this in cash — is **worked out from `source` every time**, not
saved next to it. If it were saved, the two could drift apart, and a voucher whose source says *present* while
its flag says *cash* is a bug nobody notices until somebody asks for their money.

---

# 3. `CreditMovement` — one line on the receipt roll

Something that happened to one voucher. Written once and never changed: there are no setters, and the database
has a trigger that raises an error on any attempt to update or delete.

| Field | Plain meaning |
|---|---|
| `id` | The line's id. |
| `accountId` | Whose wallet. |
| `lotId` | Which voucher. Every line names exactly one. |
| `kind` | What happened — see `MovementKind`. |
| `amount` | How much moved, in the voucher's own currency. **Always a positive number**; the kind says which direction. Negative numbers were considered and rejected: a minus that means "out" on one line and "correction" on another is how a ledger becomes unreadable. |
| `convertedAmount` | The same money in the currency the customer was actually paying in, when those differed. **Recorded, never subtracted** — a voucher's balance only ever moves in its own currency. |
| `fxRate` | The rate at that moment. Saved so an argument about exchange rates can be settled from the record instead of by recalculating at today's rate. |
| `orderId` | Which order this was for. Empty on a grant, an expiry or a cash-out. |
| `bookingReference` | Which booking this was for. Empty where none applies. |
| `idempotencyKey` | **The thing that stops the same act happening twice.** Unique in the database. Systems redeliver messages, operators double-click, jobs rerun — all normal, and all must produce one line, not two. The keys are predictable and named after the act, like `GRANT:<debt id>` or `SPEND:<order id>:<voucher id>`. |
| `occurredAt` | When. |
| `actedBy` | Who. Empty only when the system did it by itself. |
| `reason` | Why, in words. Never optional: a number that moved with no stated reason cannot be explained a year later. |

**Why keep this at all, when the vouchers already show the position?** Three reasons. A promise to an order
cannot be shown by a voucher (nothing has moved yet). A chain of vouchers cannot be made safe against
duplicates. And when the vouchers and the receipts disagree, having both is the only way to find out which one
is wrong — which is exactly what the nightly reconciliation job does.

**One line was carried on both the promise and the settlement.** In the old model the promise recorded the
order and the settlement recorded the booking, so you could not join the two: nobody could answer "which credit
paid for booking BKG-123" or "what did order X actually use". Now every line carries both.

---

# 4. The lists of allowed values

## `GrantSource` — where a voucher came from

**The most important field in the whole module.** Everything else follows from it.

| | `CANCELLATION_REFUND` | `GOODWILL` |
|---|---|---|
| in plain words | the customer's own money, coming back | a present from us |
| does it expire? | **never** | yes, a date is set when it is given |
| can they ask for cash? | yes | **never** — it can be spent with us and nothing else |
| which is spent first? | last | first |

The two helper questions on it — `refundable()` and `expires()` — are just that table in code.

**Why presents are spent first:** a present is both the money that lapses *and* the money that can never be
turned into cash. Spending it first is better for the customer on both counts.

**Why refunds never expire:** it is their own money. Expiring it would mean keeping what they paid us.

## `LotState` — where a voucher is in its life

| Value | Plain meaning |
|---|---|
| `OPEN` | Alive and spendable. May have promises standing against it — those are not part of its state. |
| `SUPERSEDED` | Partly spent. Its share went to an order and the rest lives on the change voucher it names. **Finished** — it is never spent again, never promised again, and never expires. Everything from here happens to the change voucher. |
| `SPENT` | Used up exactly, to the last cent. No change voucher, because there was no change. |
| `EXPIRED` | A present whose date passed. Only ever from `OPEN`, and never a refund. |
| `REFUNDED_OUT` | Paid back to the customer as real money. Only ever a voucher whose source allows cash. |

`isSpendable()` means "is it `OPEN`". `isSettled()` means "is it finished". Every state except `OPEN` is final:
**a settled row is never reopened.** When money comes back, we print a new voucher rather than resurrecting an
old one, so the history stays readable.

## `MovementKind` — what a receipt line records

| Value | Plain meaning |
|---|---|
| `GRANT` | A voucher was born. |
| `HOLD` | Some of a voucher was promised to one order. **Does not split it and does not change its state** — an abandoned checkout must leave nothing behind. |
| `RELEASE` | The promise ended without being used. The voucher is untouched. |
| `SPEND` | The promise became final. **The only kind that ever splits a voucher.** |
| `REVERSAL` | A spend was undone. The money comes back as a new voucher, printed from the one that was spent. |
| `EXPIRE` | A present lapsed. |
| `REFUND_OUT` | A voucher was paid back in money. |

`reduces()` says whether the kind takes money out of what the customer can spend: holding, spending, expiring
and cashing out do; granting, releasing and reversing do not.

## `CustomerCreditAccountStatus` — whether the wallet works

| Value | Plain meaning |
|---|---|
| `USABLE` | Normal. |
| `BLOCKED` | Frozen by staff. Nothing can be spent, promised or cashed out, and the displayed balance reads zero. The vouchers are all still there, and money the customer is *owed* still lands. Reversible. |

**Two values, and there is no third one waiting.** This carried `REFUND_REQUESTED` and `REFUNDED` until
nothing had ever set them — leftovers from the model the ledger replaced, where a refund was a state the whole
wallet passed through. That is the wrong grain, which is why nothing could use them: a payout concerns **one
voucher**, and the voucher already says `REFUNDED_OUT` when it has been paid. Freezing a whole wallet to pay
out a piece of it would stop the customer spending money nobody is refunding.

They were also quietly lying. The check that refuses a frozen wallet raises "account blocked" for *any* status
that is not `USABLE`, so a wallet mid-refund would have told the customer something untrue. With two values
that message is simply true. Removed in V35, which narrows the database's allowed-values check to match.

---

# 5. The helpers

## `AllocationPolicy` — which voucher to spend first

No fields; it is a rule, not a thing. It hands back a sorting order.

**For a checkout**, vouchers are sorted by:

1. **Same currency as the checkout first.** Converting is the only step that has to invent a number, so avoid
   it while there is any choice.
2. **Presents before their own money.** A present expires and can never be cashed — spend the cheaper money.
3. **Soonest to lapse first.**
4. **Oldest first.**
5. **By id** — only so that two runs on the same data always pick the same voucher.

**For a refund**, the order is just oldest first, then by id. There is no cleverness to apply: the money goes
back to the vouchers it actually came from, and which those were is a fact, not a choice.

## `RateTable` — the exchange rates for one act

| Field | Plain meaning |
|---|---|
| `to` | The currency we are converting into. |
| `rates` | A small map of "from this currency, multiply by this". |

**Why this exists at all:** so the wallet never calls a currency service. The use case looks up what it can
beforehand and hands the answers over. A missing rate is then just an *absence* — that voucher sits this
checkout out — instead of an exception thrown out of a customer's payment page. A rate the finance team has not
entered yet must never stop somebody paying.

Converting a currency to itself is always 1. That is a fact, not a rate, and it must not depend on anyone
having filled the table in.

## `UsableCredit` — what can be spent, per currency

| Field | Plain meaning |
|---|---|
| `amounts` | One total per currency. |

**Never added into a single number here.** €50 and 2000 EGP are two balances; turning them into one needs a
rate, and a rate is a fact about today rather than about the money. A single figure is something a *caller*
asks for, at a stated rate, to print on a page.

`availableIn(currency)` gives zero rather than nothing for a currency the customer does not hold, so callers
never have to check. `available()` lists what they do hold.

**What this replaced, and why:** the old version added up every grant, subtracted every use, and then threw
away any currency that came out negative. So a customer overdrawn by €40 and a customer with exactly nothing
looked identical — and the one state that should have been screaming was the one it hid. Now the balance is a
sum of voucher amounts, each of which the database keeps positive, so there is no negative left to hide.

## `Spendable` — the narrow view

An interface with a single question on it: *what can be taken out at this moment?* A collaborator that only
needs to spend depends on this instead of the whole wallet, so it cannot reach the vouchers, the freeze or the
history while it is there. The value of an interface here is everything it leaves out.

The moment is always passed in. Nothing in the domain reads the clock by itself — otherwise the one balance
everybody actually calls would be the only one that could not be tested at a fixed point in time.

## `CustomerCreditAccountRepository` — the door to storage

The domain says what it needs; the infrastructure folder provides it. Beyond the obvious save and find, the
interesting ones are:

| Method | Why it exists |
|---|---|
| `standingHoldFor(orderId)` | What one order currently has promised to it. **Read back rather than worked out again** — which voucher was promised what is already a fact, and recalculating it from today's vouchers would give a different answer once the wallet has moved on. |
| `spendFor(orderId)` / `reversalsFor(orderId)` | What an order actually used, and what has already been given back — the two numbers a refund needs so it can never return more than was taken. |
| `hasMovementWithKey` / `hasMovementWithKeyStarting` | The duplicate check. The second one exists because an act that touches several vouchers writes one line each, with the voucher id stuck on the end — so only the *family* of keys answers "has this already been done?" |
| `movementsForAccount(accountId, limit)` | A page of history for a screen. **Always bounded** — the roll grows for the life of a customer. |
| `movementsForLot(lotId)` | Everything that touched one voucher, for the nightly check. |

## `CreditException` — the ways of saying no

All refusals are **thrown, never returned**. A money operation that cannot finish must take the whole
transaction down with it: half of it applied is worse than none of it.

| Refusal | When |
|---|---|
| `InsufficientCredit` | They do not have that much. Never quietly reduced to what they do have. |
| `LotOverdrawn` | More was taken from a voucher than it holds — a bug, caught before it is written down. |
| `LotNotOpen` | The voucher is already spent, split, expired or paid out. Settled rows never reopen. |
| `NotRefundable` | Somebody tried to cash out a present. |
| `NotExpirable` | Somebody tried to expire the customer's own money. |
| `CurrencyMismatch` | A movement in one currency was applied to a voucher in another. Credit never converts inside a voucher. |
| `AlreadyHeld` | A second promise was made for one order. One order, one promise — reserving twice must not stack. |
| `AccountBlocked` | The wallet is frozen. |
| `PayoutNotVerified` | A cash-out named a payout reference that names no recorded payment refund — or one whose amount disagrees with the voucher. The record must follow the money; the message tells the operator to make the payment refund first and use the same reference. |

The list is **sealed**, which means the compiler knows every possible refusal. If somebody adds a new one, the
build stops at the place that turns refusals into error responses, until a person decides what the caller
should be told.

---

# `CreditAccountEvent` — the wallet's own diary

The receipts (`CreditMovement`) can only say what happened to a *voucher*. Freezing the wallet happens to
the wallet itself — no voucher, no money moved — so it gets its own small append-only table,
`customer_credit_account_events`: kind (`BLOCK` / `UNBLOCK`), when, who, why. Written by the operator's
use case in the same transaction as the status flip; the `UNBLOCK` entry's reason also records what the
freeze came to ("frozen 34 day(s) — goodwill expiry deferred on 2 lot(s)"). The statement weaves these into
the history with no amount; the customer's own statement gets the blocked flag and since-when, but not the
rows — the reasons are staff notes.

---

# The three traps

If you remember nothing else:

1. **A receipt line is not written until the wallet is saved.** Movements sit on the wallet's little outbox and
   only reach the database through `save(...)`. Change a wallet and let the framework flush it quietly and you
   get vouchers with no receipts behind them — the exact drift the nightly job exists to catch.
2. **A change voucher is not a grant.** Any report that means "money we have handed out" must skip anything
   with a parent, or it double-counts every split.
3. **Money can only ever come back to the same kind of voucher it left.** A present that helped pay for a
   cancelled booking comes back as a present — still not cashable, with a fresh date. Get that wrong and a gift
   silently turns into money the customer can demand.

# If somebody builds "ask for my money back"

It should **not** become a wallet status — that was the old model, and V35 removed the last of it.

A payout request should place a **hold**, exactly the way a checkout does. A hold already means "claimed, not
yet settled": it makes the money unspendable, it makes a second claim on the same voucher refuse, it survives
restarts, and the nightly check already replays it. Approving becomes the payout; rejecting or letting it
lapse becomes a release — the same two endings an order has.

It needs two things the checkout version does not: a claim id that is not an order id, and the allocation
order read from the other end (a payout may only touch vouchers that can be cashed, so it must never hold a
present). See `actions.md` → *A payout and a checkout at the same time*.
