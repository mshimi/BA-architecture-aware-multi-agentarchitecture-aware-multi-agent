-- Account linking (docs/features/account-linking.md): the credential moves off the users row into a child
-- table, one row per way in — so an account can hold a password AND a Google identity and sign in with
-- either. A child table, deliberately not the once-wished JSONB: provider-subject lookup is the login hot
-- path, and the uniqueness below must span users, which no JSON document can promise.
create table user_credentials (
    id uuid not null,
    user_id uuid not null,
    signup_source varchar(255) not null check ((signup_source in ('EMAIL','GOOGLE','APPLE','FACEBOOK'))),
    password_hash varchar(255),
    provider_user_id varchar(255),
    provider_email varchar(255),
    provider_name varchar(255),
    linked_at timestamp(6) with time zone,
    primary key (id),
    -- One account per provider identity — password rows carry a NULL subject and never collide.
    constraint ux_user_credentials_identity unique (signup_source, provider_user_id),
    -- One credential per provider per account (the EMAIL "provider" included: at most one password).
    constraint ux_user_credentials_per_provider unique (user_id, signup_source)
);
create index idx_user_credentials_user on user_credentials (user_id);

-- Every existing account's single credential becomes its first row. linked_at stays NULL — these are the
-- credentials the accounts were born with, not later links.
insert into user_credentials (id, user_id, signup_source, password_hash, provider_user_id, provider_email,
                              provider_name, linked_at)
select gen_random_uuid(), id, signup_source, password_hash, provider_user_id, provider_email, provider_name,
       null
from users
where signup_source is not null;

-- Optimistic lock on the account row — and the "is this new?" signal that makes Spring Data persist a
-- fresh aggregate instead of merging it (a merge-born managed copy holds an untracked collection, and a
-- credential removal then never reaches the database).
alter table users add column version bigint not null default 0;

-- The users row keeps signup_source (the historical "how the account came to be" — check-constrained,
-- feeding the profile's contact-address semantics) and sheds every proof column.
alter table users drop constraint if exists ux_users_provider_identity;
alter table users drop column password_hash;
alter table users drop column provider_user_id;
alter table users drop column provider_email;
alter table users drop column provider_name;

-- Two new courtesy mails: a sign-in method was linked / unlinked. Hit the moment an admin saves an
-- override wording for either.
alter table email_templates drop constraint if exists email_templates_kind_check;
alter table email_templates add constraint email_templates_kind_check
    check (kind in ('VERIFY_EMAIL', 'PASSWORD_RESET', 'BOOKING_CONFIRMATION', 'PICKUP_DETAILS',
                    'MEETING_POINT_CHANGED', 'REVIEW_INVITATION', 'SUPPORT_REPLY', 'SUPPORT_TICKET_ALERT',
                    'SUPPLIER_CANCELLATION', 'BOOKING_REQUEST_RECEIVED', 'BOOKING_REQUEST_CONFIRMED',
                    'BOOKING_REQUEST_DECLINED', 'SUPPLIER_BOOKING_REQUEST', 'SUPPLIER_REQUEST_LAPSED',
                    'SUPPLIER_REQUEST_WITHDRAWN', 'EMAIL_CHANGE_CONFIRM', 'EMAIL_CHANGE_NOTICE',
                    'CREDENTIAL_LINKED', 'CREDENTIAL_UNLINKED'));
