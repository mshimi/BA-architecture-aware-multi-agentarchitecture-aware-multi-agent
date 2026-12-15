-- ON-REQUEST BOOKING: the SUPPLIER_REQUEST_WITHDRAWN mail kind arrived after V10 rewrote this CHECK,
-- so saving an admin override wording for it would violate the constraint. Widen it once more.
alter table email_templates drop constraint if exists email_templates_kind_check;
alter table email_templates add constraint email_templates_kind_check
    check (kind in ('VERIFY_EMAIL', 'PASSWORD_RESET', 'BOOKING_CONFIRMATION', 'PICKUP_DETAILS',
                    'REVIEW_INVITATION', 'SUPPORT_REPLY', 'SUPPORT_TICKET_ALERT', 'SUPPLIER_CANCELLATION',
                    'BOOKING_REQUEST_RECEIVED', 'BOOKING_REQUEST_CONFIRMED', 'BOOKING_REQUEST_DECLINED',
                    'SUPPLIER_BOOKING_REQUEST', 'SUPPLIER_REQUEST_LAPSED', 'SUPPLIER_REQUEST_WITHDRAWN'));
