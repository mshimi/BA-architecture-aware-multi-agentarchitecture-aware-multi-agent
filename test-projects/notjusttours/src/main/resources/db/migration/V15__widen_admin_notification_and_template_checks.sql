-- Fulfilment's silent operations start announcing (actions.md ⚠ sweep) — the two baseline CHECKs their
-- new consumers write fresh enum values into.

-- The ops alert on a restated flight (AdminEventType.FLIGHT_CHANGED).
alter table admin_notifications drop constraint if exists admin_notifications_type_check;
alter table admin_notifications add constraint admin_notifications_type_check
    check (type in ('SUPPORT_NEW_TICKET', 'SUPPORT_NEW_MESSAGE', 'PAYMENT_MISMATCH', 'BOOKING_REQUEST',
                    'FLIGHT_CHANGED'));

-- The moved-meeting-point customer mail — hit the moment an admin saves an override wording for it.
alter table email_templates drop constraint if exists email_templates_kind_check;
alter table email_templates add constraint email_templates_kind_check
    check (kind in ('VERIFY_EMAIL', 'PASSWORD_RESET', 'BOOKING_CONFIRMATION', 'PICKUP_DETAILS',
                    'MEETING_POINT_CHANGED', 'REVIEW_INVITATION', 'SUPPORT_REPLY', 'SUPPORT_TICKET_ALERT',
                    'SUPPLIER_CANCELLATION', 'BOOKING_REQUEST_RECEIVED', 'BOOKING_REQUEST_CONFIRMED',
                    'BOOKING_REQUEST_DECLINED', 'SUPPLIER_BOOKING_REQUEST', 'SUPPLIER_REQUEST_LAPSED',
                    'SUPPLIER_REQUEST_WITHDRAWN'));
