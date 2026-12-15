-- One-time rollout grant. Revoked administrators retain their existing state.
with changed as (
    update admins a
    set permissions = (
            select jsonb_agg(distinct permission)
            from jsonb_array_elements(
                coalesce(a.permissions, '[]'::jsonb)
                || '["VIEW_REGISTRATION_SECURITY","MANAGE_REGISTRATION_SECURITY"]'::jsonb
            ) as grants(permission)
        ),
        updated_at = current_timestamp,
        updated_by = null,
        version = version + 1
    where status = 'ACTIVE'
      and not coalesce(permissions, '[]'::jsonb)
          @> '["VIEW_REGISTRATION_SECURITY","MANAGE_REGISTRATION_SECURITY"]'::jsonb
    returning user_id, permissions, updated_at
)
insert into audit_entries
    (id, action, actor_id, target_type, target_id, detail,
     occurred_at, recorded_at, dedupe_key)
select gen_random_uuid(), 'ADMIN_PERMISSIONS_CHANGED', null, 'ADMIN',
       user_id::text,
       jsonb_build_object(
           'reason', 'Registration security rollout',
           'permissions', permissions::text
       ),
       updated_at, current_timestamp,
       'migration:V37:registration-security:' || user_id::text
from changed
on conflict (dedupe_key) do nothing;
