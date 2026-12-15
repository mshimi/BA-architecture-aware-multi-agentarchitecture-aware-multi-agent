-- The city polygon column arrives NULLABLE (owner decision): existing rows keep NULL until an
-- admin draws them — nothing else in the database changes, no backfill, no constraint. The
-- NOT-NULL rule lives in Java: City.add refuses to create a city without a polygon.
alter table cities add column if not exists polygon jsonb;