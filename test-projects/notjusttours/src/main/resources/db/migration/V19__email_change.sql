-- Email change (docs/features/email-change.md): the sign-in address moves only after the NEW mailbox
-- proves itself. The pending address waits on the user row — the token stays what it is everywhere else,
-- a hashed proof of possession with no payload; a second request overwrites the pending value, so only
-- the latest ask can land.
alter table users add column pending_email varchar(255);

-- The new single-use token type. A signup-activation token and a move-the-account token must not be
-- interchangeable, so EMAIL_VERIFICATION is not reused (Token.consume checks the type).
alter table tokens drop constraint if exists tokens_type_check;
alter table tokens add constraint tokens_type_check
    check (type in ('EMAIL_VERIFICATION', 'PASSWORD_RESET', 'EMAIL_CHANGE'));

-- Two new mails: the confirmation to the new address (carries the link) and the plain notice to the old
-- one (no token — the courtesy that makes a hijack attempt visible). Hit the moment an admin saves an
-- override wording for either.
alter table email_templates drop constraint if exists email_templates_kind_check;
alter table email_templates add constraint email_templates_kind_check
    check (kind in ('VERIFY_EMAIL', 'PASSWORD_RESET', 'BOOKING_CONFIRMATION', 'PICKUP_DETAILS',
                    'MEETING_POINT_CHANGED', 'REVIEW_INVITATION', 'SUPPORT_REPLY', 'SUPPORT_TICKET_ALERT',
                    'SUPPLIER_CANCELLATION', 'BOOKING_REQUEST_RECEIVED', 'BOOKING_REQUEST_CONFIRMED',
                    'BOOKING_REQUEST_DECLINED', 'SUPPLIER_BOOKING_REQUEST', 'SUPPLIER_REQUEST_LAPSED',
                    'SUPPLIER_REQUEST_WITHDRAWN', 'EMAIL_CHANGE_CONFIRM', 'EMAIL_CHANGE_NOTICE'));
