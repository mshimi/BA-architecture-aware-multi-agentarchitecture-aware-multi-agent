-- ON-REQUEST BOOKING, phase 2 follow-up: V8 added the request columns but left the V1 baseline's
-- status CHECK constraint enumerating only the six original statuses — the first submitRequest
-- died on it ("new row violates check constraint orders_status_check"). Widen it to the full
-- lifecycle. (The integration tests missed this because a rolled-back test transaction never
-- flushed the insert; the flow test now flushes explicitly.)
alter table orders drop constraint if exists orders_status_check;
alter table orders add constraint orders_status_check
    check (status in ('CHECKOUT', 'CONFIRMATION_REQUESTED', 'CONFIRMED', 'AWAITING_PAYMENT',
                      'PAID', 'DECLINED', 'PAYMENT_FAILED', 'EXPIRED', 'SUPERSEDED'));
