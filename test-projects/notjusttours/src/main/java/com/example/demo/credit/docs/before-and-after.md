# The old credit model and the new one, side by side

An honest comparison of what was replaced and what replaced it — including the things the old shape did
**better**, because it did several, and knowing which ones is what stops us drifting back into them by accident.

## What the old one was

Three kinds of row, hanging off the account:

```
CustomerCreditAccount
├── CreditGrants   → List<CreditGrant>      money given, one row per gift or refund
└── CreditUsages   → List<ReservedUsage>    money promised to a checkout
                   → List<RedeemedUsage>    money actually spent
```

| Class | Fields it carried |
|---|---|
| `CreditGrant` | `id`, `bookingReference`, `originalAmount`, `source`, `grantedBy`, `grantedAt` |
| `ReservedUsage` | `id`, `orderId`, `amount`, `convertedAmount`, `fxRate`, `state`, `reservedAt` |
| `RedeemedUsage` | `id`, `grantId`, `bookingReference`, `amount`, `convertedAmount`, `fxRate`, `reservedAt`, `redeemedAt` |

The balance was arithmetic over all three: add every grant, subtract every standing hold, subtract every spend,
per currency.

## What the new one is

```
CustomerCreditAccount
├── CreditLot       a spendable unit that splits when partly spent
└── CreditMovement  append-only, one row per act, with an idempotency key
```

Full field-by-field explanation in [`domain.md`](domain.md).

---

# What the old model did better

## 1. One truth, so it could not drift

This is the strongest thing about it and the biggest thing we gave up.

The old balance was **derived**. Nothing stored "what is left of this grant" — you added the grants and
subtracted the usages, and the answer was correct by construction. There was no second copy of the truth to
disagree with the first.

The new model keeps the position on the lots **and** the history in the movements. Two representations of one
fact, which is exactly the arrangement that goes quietly wrong: a lot written outside the aggregate, a movement
that failed to save with its lot, a bug in a split. That is why `ReconcileCreditJob` exists and runs every
night. **The old model needed no such job, because it could not have that class of bug.**

## 2. Far fewer rows, and they never multiply

A grant was one row for its whole life. In the new model, a €50 lot spent three times leaves four rows: the
original, two intermediate remainders, and the last remainder. Activity multiplies rows.

## 3. "How much have we given this customer?" was just a sum

Add up the grants. Done.

In the new model, remainders are lots too, and a remainder is **not** money anybody gave anyone — it is what
was left of money already given. Every report that means "granted" must filter `derived_from IS NULL`, and the
first person who forgets doubles every total. That trap is permanent and it is written on the class in capital
letters for a reason.

## 4. Fewer things to learn

Old: two ideas (grant, usage) and one small state enum. New: lots **and** movements, five lot states, seven
movement kinds, three different link fields, an allocation policy, a rate table, and a rule about which of the
two representations is authoritative in which situation.

A new developer understood the old model in ten minutes. The new one takes an afternoon and a document.

## 5. The whole life of a spend was on one row

`RedeemedUsage` carried both `reservedAt` and `redeemedAt` — when the money was promised and when it became
final, in one place. The new model splits that across a `HOLD` movement and a `SPEND` movement, and answering
"how long was this held?" means joining two rows.

## 6. A mistake could be fixed

No append-only trigger, so a wrong row could be corrected with an `UPDATE`. In the new model a mistake needs a
compensating entry, and the wrong line stays visible forever.

That is a genuine convenience, and it is also the next section's first item. It cuts both ways, and which way
it cuts depends on whether you would rather be able to tidy up or be able to prove what happened.

---

# What the new model does better

## 1. It can express things the old one had no room for

Three, and none of them were small:

**Expiry.** `CreditGrant` had no expiry field at all. Goodwill that lapses after a year was simply not
expressible — you could write the policy in a document, and nothing in the system could act on it.

**What became of the money.** A grant had no state. A lot says `OPEN`, `SUPERSEDED`, `SPENT`, `EXPIRED` or
`REFUNDED_OUT`, so a statement can say *"€40 expired on 3 August"* instead of money quietly ceasing to appear.

**Which money paid for what.** Look closely at the two usage rows above: `ReservedUsage` has an `orderId` and
**no grant id**; `RedeemedUsage` has a `grantId` and **no order id**. So a hold and the spend it became could
not be joined. Neither *"which credit paid for booking BKG-123"* nor *"what did order X actually consume"* had
an answer, and reversing a refund onto the money it came from was impossible in principle, not just unwritten.

## 2. An overdraft could not hide

The old balance ended with one line:

```java
byCurrency.values().removeIf(amount -> !amount.isPositive());
```

A customer overdrawn by €40 and a customer with exactly nothing read **identically**. The one state that
should have been screaming was the one it deleted, and nothing could say which grant was wrong.

The new balance is a sum of lot amounts, each of which a database check keeps positive. There is no negative
left to hide.

## 3. Redelivery is safe

The old model had no idempotency key anywhere. Every write depended on being called exactly once — in a system
where Modulith redelivers events, operators double-click, and jobs rerun. Every movement now carries a
unique-indexed key, and the same act twice produces one row.

## 4. The rules follow from the data

`GrantSource` existed before, and nothing derived anything from it. Now it decides everything: whether a lot
expires, whether it can be cashed out, and where it sits in the spending order. `refundable` is computed from
it rather than stored beside it, so the two can never disagree.

## 5. Reading a balance does not read the history

Old: three eager lists, one of which — the spends — grows forever. Every balance read loaded every spend the
customer had ever made.

New: a sum over open lots, which are bounded at a few dozen. The movement log is never loaded to answer a
balance, and the statement asks for a bounded page of it.

## 6. The invariants live in code rather than in mappings

The old "only standing holds count" rule was an `@SQLRestriction("state = 'RESERVED'")` annotation on a
collection. An invariant enforced by an annotation on a mapping is one refactor away from being gone, and its
absence would not fail a test — it would just quietly overstate every balance.

## 7. Spending order is a decision, not an accident

The old order was FIFO because a `@OrderBy("grantedAt ASC")` on the grants list happened to make the loop take
them oldest first. `AllocationPolicy` now states it: same currency first, then gifts before the customer's own
money, then soonest to lapse, then oldest — each line with a reason.

---

# What the new model costs, permanently

These are not defects to be fixed later. They are the price of the shape, and they stay:

| Cost | What it means day to day |
|---|---|
| Two representations | A nightly reconciliation job, and a real answer needed when it reports drift. |
| Row growth | Splits multiply rows. Bounded per customer in practice — a few dozen — but it grows with activity where the old one did not. |
| The `derived_from` filter | Every "how much have we granted" query must exclude remainders, forever. |
| Inheritance by copy | A remainder copies its parent's source, expiry and origin. Copies drift; exactly one factory method is allowed to mint them, and that discipline has to hold. |
| Corrections are entries | Fixing a mistake means adding a line, not editing one. More ceremony, and the wrong line stays on the record. |
| More writes | A checkout that draws on three lots writes three hold rows, then three spend rows, plus the splits. |

---

# The question that actually decided it

Not "which is cleaner". This one:

> **A customer cancels a booking that a €40 goodwill gift helped pay for. What comes back?**

A gift can be spent with us and never turned into cash. So the €40 must come back as a gift — still not
cashable, still with a date on it.

In the old model that was **not answerable**. The hold recorded no grant id, so nothing could say the money had
come from a gift rather than from a refund. Whatever came back would have been a new grant, and a new grant is
refundable — so every cancellation of a booking a gift helped pay for silently turned money that could only
ever be spent into money the customer could demand in cash. Nothing in the ledger would have shown it.

That is not a bug you fix by adding a column. `ReservedUsage` would need to know its grant, which means a hold
must be against a specific piece of money, which means a piece of money must be a thing with a life of its
own — and once you have that, you have lots. **The lot model is what the answer to that question looks like.**

---

# When the old shape would have been the right choice

If credit were a single-currency loyalty balance with no expiry, no cash-out, and no distinction between money
we gave and money the customer paid — the old model would be the better design. It is simpler, it has one
source of truth, it needs no reconciliation, and every extra thing in the new model would be unearned
complexity.

The new one earns its cost from four facts about this business, and only those four:

1. Money comes from two sources with **opposite rules** (a gift expires and cannot be cashed; their own money
   never expires and can be).
2. Credit is held in **several currencies**.
3. A booking can be **cancelled long after** it was paid for, and the refund has to know how it was funded.
4. Everything is driven by **events that get redelivered**, so no write may depend on happening exactly once.

Take any one of those away and the balance tips. That is worth re-checking before the next change, rather than
assuming the current shape is permanently right.
