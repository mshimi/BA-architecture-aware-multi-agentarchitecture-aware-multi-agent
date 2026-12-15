-- ON-REQUEST BOOKING: the customer may withdraw their own request before paying (OrderStatus.CANCELLED).
-- The status CHECK is widened once more — same drill as V9.
alter table orders drop constraint if exists orders_status_check;
alter table orders add constraint orders_status_check
    check (status in ('CHECKOUT', 'CONFIRMATION_REQUESTED', 'CONFIRMED', 'AWAITING_PAYMENT',
                      'PAID', 'DECLINED', 'CANCELLED', 'PAYMENT_FAILED', 'EXPIRED', 'SUPERSEDED'));
