-- Grant the cleanup permission to existing active administrators.
with changed as (
    update admins a
    set permissions = (
            select jsonb_agg(distinct permission)
            from jsonb_array_elements(
                coalesce(a.permissions, '[]'::jsonb)
                || '["DELETE_UNVERIFIED_CUSTOMERS"]'::jsonb
            ) as grants(permission)
        ),
        updated_at = current_timestamp,
        updated_by = null,
        version = version + 1
    where status = 'ACTIVE'
      and not coalesce(permissions, '[]'::jsonb)
          @> '["DELETE_UNVERIFIED_CUSTOMERS"]'::jsonb
    returning user_id, permissions, updated_at
)
insert into audit_entries
    (id, action, actor_id, target_type, target_id, detail,
     occurred_at, recorded_at, dedupe_key)
select gen_random_uuid(), 'ADMIN_PERMISSIONS_CHANGED', null, 'ADMIN',
       user_id::text,
       jsonb_build_object(
           'reason', 'Unverified customer cleanup rollout',
           'permissions', permissions::text
       ),
       updated_at, current_timestamp,
       'migration:V40:customer-cleanup:' || user_id::text
from changed
on conflict (dedupe_key) do nothing;
