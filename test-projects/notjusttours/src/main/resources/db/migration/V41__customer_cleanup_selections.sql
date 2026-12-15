create table customer_cleanup_selections (
    id uuid primary key,
    actor_id uuid not null,
    search_as_of timestamptz not null,
    created_within_hours integer not null
        check (created_within_hours between 1 and 8760),
    minimum_age_hours integer not null
        check (minimum_age_hours between 0 and 8760),
    prepared_at timestamptz not null,
    expires_at timestamptz not null,
    confirmed_at timestamptz,
    completed_at timestamptz,
    status varchar(16) not null
        check (status in ('PREPARED', 'RUNNING', 'COMPLETED')),
    selected_count bigint not null check (selected_count > 0),
    check (minimum_age_hours < created_within_hours),
    check (search_as_of <= prepared_at),
    check (expires_at = prepared_at + interval '24 hours'),
    check (
        (status = 'PREPARED' and confirmed_at is null and completed_at is null)
        or (status = 'RUNNING' and confirmed_at is not null and completed_at is null)
        or (status = 'COMPLETED' and confirmed_at is not null and completed_at is not null)
    )
);

create index ix_customer_cleanup_selections_actor
    on customer_cleanup_selections (actor_id, prepared_at desc);
create index ix_customer_cleanup_selections_expiry
    on customer_cleanup_selections (expires_at);

-- No foreign key to users: selection results survive permanent account removal.
create table customer_cleanup_items (
    selection_id uuid not null
        references customer_cleanup_selections(id) on delete cascade,
    account_id uuid not null,
    status varchar(16) not null default 'PENDING'
        check (status in ('PENDING', 'DELETED', 'SKIPPED', 'FAILED')),
    reason_code varchar(64),
    processed_at timestamptz,
    primary key (selection_id, account_id),
    check (
        (status = 'PENDING' and processed_at is null and reason_code is null)
        or (status = 'DELETED' and processed_at is not null and reason_code is null)
        or (status in ('SKIPPED', 'FAILED')
            and processed_at is not null and reason_code is not null)
    )
);

create index ix_customer_cleanup_items_pending
    on customer_cleanup_items (selection_id, account_id)
    where status = 'PENDING';

create index ix_customer_profiles_cleanup_created
    on customer_profiles (created_at, user_id);
create index ix_users_pending_email_customers
    on users (id)
    where role = 'CUSTOMER'
      and signup_source = 'EMAIL'
      and state = 'PENDING_VERIFICATION';

alter table audit_entries drop constraint audit_entries_action_check;
alter table audit_entries add constraint audit_entries_action_check
    check (action in (
        'ADMIN_PROVISIONED', 'ADMIN_PERMISSIONS_CHANGED', 'ADMIN_REVOKED',
        'PAYOUT_RECORDED', 'SUPPLIER_PAYMENT_RECORDED',
        'ADJUSTMENT_ENTERED', 'ADJUSTMENT_CANCELLED',
        'CREDIT_GRANTED', 'CREDIT_CASHED_OUT',
        'CREDIT_ACCOUNT_BLOCKED', 'CREDIT_ACCOUNT_UNBLOCKED',
        'PAYOUT_REQUEST_DECIDED',
        'BOOKING_BLOCKED', 'BOOKING_REOPENED', 'MONEY_ADJUSTED', 'MONEY_OWED',
        'TRIP_CANCELLED', 'RIDE_CANCELLED',
        'CUSTOMER_CLEANUP_CONFIRMED', 'UNVERIFIED_CUSTOMER_DELETED'
    ));
