-- ON-REQUEST BOOKING, the other two baseline CHECKs the feature writes new enum values into
-- (V9's sibling — split because a dev database had already applied V9 before the audit found these).

-- The ops safety-net notification raised on every submit (AdminEventType.BOOKING_REQUEST).
alter table admin_notifications drop constraint if exists admin_notifications_type_check;
alter table admin_notifications add constraint admin_notifications_type_check
    check (type in ('SUPPORT_NEW_TICKET', 'SUPPORT_NEW_MESSAGE', 'PAYMENT_MISMATCH', 'BOOKING_REQUEST'));

-- The five new mail kinds — hit the moment an admin saves an override wording for one of them.
alter table email_templates drop constraint if exists email_templates_kind_check;
alter table email_templates add constraint email_templates_kind_check
    check (kind in ('VERIFY_EMAIL', 'PASSWORD_RESET', 'BOOKING_CONFIRMATION', 'PICKUP_DETAILS',
                    'REVIEW_INVITATION', 'SUPPORT_REPLY', 'SUPPORT_TICKET_ALERT', 'SUPPLIER_CANCELLATION',
                    'BOOKING_REQUEST_RECEIVED', 'BOOKING_REQUEST_CONFIRMED', 'BOOKING_REQUEST_DECLINED',
                    'SUPPLIER_BOOKING_REQUEST', 'SUPPLIER_REQUEST_LAPSED'));
