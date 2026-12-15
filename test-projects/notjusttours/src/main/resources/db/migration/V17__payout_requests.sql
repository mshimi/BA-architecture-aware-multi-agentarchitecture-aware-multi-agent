-- The customer payout-request flow (credit/docs/actions.md "What changes if a refund becomes a request"):
-- a request takes a HOLD exactly as a checkout does, so the money it asks for cannot be spent while an
-- operator decides.

-- The claim column stops lying: a hold's claimant is an order OR a payout request now, and the idempotency
-- key's prefix says which. Same data, honest name.
alter table customer_credit_movements rename column order_id to claim_id;
alter index if exists idx_credit_movements_order rename to idx_credit_movements_claim;

-- The request desk. One row per ask; the held money lives in the movement log under claim_id = id.
create table credit_payout_requests (
    id uuid not null,
    customer_id uuid not null,
    amount numeric(19,4) not null,
    currency varchar(3) not null check ((currency in ('USD','EUR','GBP','EGP'))),
    destination varchar(500) not null,
    status varchar(16) not null check ((status in ('REQUESTED','APPROVED','REJECTED','WITHDRAWN'))),
    decision_note varchar(500),
    payout_ref varchar(120),
    requested_at timestamp(6) with time zone not null,
    decided_at timestamp(6) with time zone,
    decided_by uuid,
    primary key (id)
);
create index idx_payout_requests_customer on credit_payout_requests (customer_id);
create index idx_payout_requests_status on credit_payout_requests (status);

-- The ops alert on a new request (AdminEventType.PAYOUT_REQUEST).
alter table admin_notifications drop constraint if exists admin_notifications_type_check;
alter table admin_notifications add constraint admin_notifications_type_check
    check (type in ('SUPPORT_NEW_TICKET', 'SUPPORT_NEW_MESSAGE', 'PAYMENT_MISMATCH', 'BOOKING_REQUEST',
                    'FLIGHT_CHANGED', 'PAYOUT_REQUEST'));
