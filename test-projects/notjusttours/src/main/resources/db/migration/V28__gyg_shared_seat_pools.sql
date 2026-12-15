-- Shared channel configuration; no foreign catalog keys or catalog seat writes.
create table gyg_domain_inventory_pools (
    storage_key text primary key,
    environment varchar(32) not null check (environment in ('CERTIFICATION','SANDBOX','PRODUCTION')),
    id uuid not null,
    excursion_id uuid not null,
    version bigint not null check (version >= 0),
    schema_version integer not null check (schema_version = 1),
    snapshot jsonb not null,
    unique(environment,id),
    unique(environment,excursion_id)
);
-- New day snapshot fields are optional on legacy rows. Legacy days without source facts cannot sell.
create table gyg_inventory_changes (
    id bigserial primary key,
    environment varchar(32) not null,
    pool_id uuid not null,
    activity_date date,
    created_at timestamptz not null default now(),
    delivered_at timestamptz
);
create index ix_gyg_inventory_changes_pending on gyg_inventory_changes(id) where delivered_at is null;

create table gyg_inventory_commands (
    environment varchar(32) not null,
    command_key varchar(200) not null,
    payload jsonb not null,
    response jsonb not null,
    primary key(environment,command_key)
);
