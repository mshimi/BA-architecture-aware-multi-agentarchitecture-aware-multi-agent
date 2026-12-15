-- Location grows a denormalized plain-English name; the translated JSON column stays untouched
-- (owner requirement: nothing is deleted, nothing existing changes shape).
alter table locations add column if not exists en_name varchar(4000);

-- ENGLISH first, deterministic any-language fallback second (a real dev row lacks ENGLISH — keys
-- are Language enum names, sorted alphabetically for the fallback, mirroring the aggregate's
-- englishOrFallback helper). Every row's name is converter-written JSON; a non-JSON value failing
-- the cast should fail this migration loudly rather than be skipped.
update locations
set en_name = coalesce(
        name::jsonb ->> 'ENGLISH',
        (select t.value from jsonb_each_text(name::jsonb) as t order by t.key limit 1))
where en_name is null;
