-- Explicit Sandbox offers; production source coordination is intentionally separate.
create table gyg_private_departures (
 environment varchar(32) not null check (environment='SANDBOX'),
 supplier_product_id text not null,
 start_instant timestamptz not null,
 snapshot jsonb not null,
 primary key(environment,supplier_product_id,start_instant)
);
-- This table is evidence of local simulated delivery, never evidence of a remote GYG acknowledgement.
create table gyg_sandbox_notifications (
 change_id bigint not null references gyg_inventory_changes(id),
 product_id text not null,
 payload jsonb not null,
 recorded_at timestamptz not null default current_timestamp,
 primary key(change_id,product_id)
);
