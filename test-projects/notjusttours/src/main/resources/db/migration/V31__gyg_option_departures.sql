-- Dated supplier prices owned exclusively by the GYG module.
create table gyg_option_departures (
    environment varchar(20) not null check (environment in ('SANDBOX','PRODUCTION')),
    supplier_product_id varchar(200) not null,
    start_instant timestamptz not null,
    snapshot jsonb not null,
    primary key (environment,supplier_product_id,start_instant)
);
