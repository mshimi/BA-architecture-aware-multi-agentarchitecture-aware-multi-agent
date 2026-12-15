-- en_name becomes NOT NULL: V2 backfilled every row, and the aggregate fills it on every write.
-- Defensive sweep first — only a name with an empty JSON object (never written by the application)
-- could have left NULL behind; the slug is the honest stand-in for such a row.
update locations set en_name = slug where en_name is null;
alter table locations alter column en_name set not null;
