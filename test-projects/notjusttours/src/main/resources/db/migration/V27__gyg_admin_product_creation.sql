-- Original response and aggregate commit in one transaction; scope keys to actor and environment.
CREATE TABLE gyg_admin_product_commands (
    environment varchar(32) NOT NULL,
    actor_id uuid NOT NULL,
    command_key varchar(128) NOT NULL,
    fingerprint varchar(64) NOT NULL,
    result_state jsonb,
    result_version bigint,
    created_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (environment, actor_id, command_key),
    CHECK ((result_state IS NULL) = (result_version IS NULL))
);

-- Editorial strings in the experimental v1 product documents become Translated English entries.
-- Empty strings become empty translation maps. Existing translated maps stay unchanged.
CREATE FUNCTION pg_temp.gyg_translated(value jsonb) RETURNS jsonb
LANGUAGE sql IMMUTABLE AS $$
    SELECT CASE
        WHEN jsonb_typeof(value) = 'string' THEN
            CASE WHEN value #>> '{}' = '' THEN '{}'::jsonb
                 ELSE jsonb_build_object('ENGLISH', value #>> '{}') END
        ELSE coalesce(value, 'null'::jsonb)
    END
$$;

UPDATE gyg_domain_products
SET snapshot = jsonb_set(
    CASE WHEN jsonb_typeof(snapshot->'content') = 'object' THEN
        jsonb_set(jsonb_set(snapshot, '{content,title}', pg_temp.gyg_translated(snapshot#>'{content,title}')),
                  '{content,description}', pg_temp.gyg_translated(snapshot#>'{content,description}'))
    ELSE snapshot END,
    '{options}',
    coalesce((SELECT jsonb_agg(
        jsonb_set(jsonb_set(option, '{title}', pg_temp.gyg_translated(option->'title')),
                  '{description}', pg_temp.gyg_translated(option->'description'))
        ORDER BY ordinal)
        FROM jsonb_array_elements(snapshot->'options') WITH ORDINALITY AS elements(option, ordinal)), '[]'::jsonb)
);
