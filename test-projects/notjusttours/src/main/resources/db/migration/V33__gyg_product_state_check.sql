-- Local sales lifecycle: the denormalized product state column now carries every lifecycle value.
-- Option states stay inside the JSONB snapshot; transitions are an additive snapshot field (schema_version 1).
alter table gyg_domain_products
    add constraint ck_gyg_domain_products_state check (state in ('DRAFT', 'ENABLED', 'DISABLED', 'ARCHIVED'));
