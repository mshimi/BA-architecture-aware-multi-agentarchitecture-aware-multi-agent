-- New domain persistence, separate from the retired V24/V25 certification schema.
-- Documents hold complete aggregates; relational columns enforce identity and support command lookups.
-- No changes to catalog, storefront capacity, payment or fulfilment tables.
create table gyg_domain_products (
    storage_key text primary key,
    environment varchar(32) not null check (environment in ('CERTIFICATION', 'SANDBOX', 'PRODUCTION')),
    id uuid not null,
    version bigint not null check (version >= 0),
    schema_version integer not null check (schema_version = 1),
    state varchar(32) not null,
    remote_activity_id bigint,
    snapshot jsonb not null,
    unique (environment, id),
    unique (environment, storage_key),
    unique (environment, remote_activity_id)
);

-- Lookup/uniqueness index for owned options, never an independent aggregate repository.
create table gyg_domain_option_keys (
    environment varchar(32) not null,
    owner_key text not null,
    option_id uuid not null,
    supplier_product_id text not null,
    excursion_id uuid not null,
    remote_option_id bigint,
    primary key (environment, option_id),
    unique (environment, supplier_product_id),
    unique (environment, remote_option_id),
    foreign key (environment, owner_key) references gyg_domain_products (environment, storage_key)
);
create index ix_gyg_domain_options_owner on gyg_domain_option_keys (owner_key);
create index ix_gyg_domain_options_source on gyg_domain_option_keys (environment, excursion_id);

create table gyg_domain_inventory_days (
    storage_key text primary key,
    environment varchar(32) not null check (environment in ('CERTIFICATION', 'SANDBOX', 'PRODUCTION')),
    pool_id uuid not null,
    activity_date date not null,
    version bigint not null check (version >= 0),
    schema_version integer not null check (schema_version = 1),
    snapshot jsonb not null,
    unique (environment, pool_id, activity_date)
);

create table gyg_domain_reservations (
    storage_key text primary key,
    environment varchar(32) not null check (environment in ('CERTIFICATION', 'SANDBOX', 'PRODUCTION')),
    id uuid not null,
    reference text not null,
    state varchar(32) not null check (state in ('HELD', 'CONSUMED', 'RELEASED', 'EXPIRED')),
    expires_at timestamp with time zone not null,
    gyg_booking_reference text not null,
    version bigint not null check (version >= 0),
    schema_version integer not null check (schema_version = 1),
    snapshot jsonb not null,
    unique (environment, id),
    unique (environment, reference)
);
create index ix_gyg_domain_reservations_expiry on gyg_domain_reservations (environment, expires_at, id)
    where state = 'HELD';

create table gyg_domain_bookings (
    storage_key text primary key,
    environment varchar(32) not null check (environment in ('CERTIFICATION', 'SANDBOX', 'PRODUCTION')),
    id uuid not null,
    reference text not null,
    reservation_id uuid not null,
    gyg_booking_reference text not null,
    version bigint not null check (version >= 0),
    schema_version integer not null check (schema_version = 1),
    snapshot jsonb not null,
    unique (environment, id),
    unique (environment, reference),
    unique (environment, reservation_id),
    foreign key (environment, reservation_id) references gyg_domain_reservations (environment, id)
);
-- Deliberately nonunique: amendments reuse the remote booking reference.
create index ix_gyg_domain_bookings_remote on gyg_domain_bookings (environment, gyg_booking_reference);

