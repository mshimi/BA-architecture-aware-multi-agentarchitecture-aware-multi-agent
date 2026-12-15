-- Same posture as V4 for cities: the area polygon column arrives NULLABLE (owner decision) —
-- existing rows keep NULL until an admin draws them, nothing else changes, no backfill, no
-- constraint. The NOT-NULL rule lives in Java: Area.add refuses an area without a polygon.
alter table areas add column if not exists polygon jsonb;