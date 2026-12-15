-- Module-owned, environment-specific defaults. Intentionally no seeded commercial rates.
create table gyg_configuration (
    environment varchar(32) primary key check (environment in ('SANDBOX','CERTIFICATION','PRODUCTION')),
    version bigint not null check (version >= 0),
    commission_percentage numeric(7,4) not null check (commission_percentage >= 0 and commission_percentage < 100),
    minimum_lead_hours integer not null check (minimum_lead_hours between 0 and 8760),
    updated_by uuid not null,
    updated_at timestamptz not null
);
