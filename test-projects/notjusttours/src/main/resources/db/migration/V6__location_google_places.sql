-- GEO REFACTOR: locations learn Google — the adopted-place id, a nullable legacy area link,
-- and room for the extended type set. Existing data is untouched.
alter table locations add column if not exists google_place_id varchar(255);

-- Adopting the same hotel twice must be impossible at the database, not just in code.
create unique index if not exists ux_locations_google_place_id
    on locations (google_place_id) where google_place_id is not null;

-- HYBRID area link: which area a location belongs to is resolved dynamically from its
-- coordinates against the area polygons; the stored column stays only as the fallback for
-- legacy rows. Adopted places never store one.
alter table locations alter column area_id drop not null;

-- V1's check constraint hardcodes the original four types; the extended enum needs it widened.
alter table locations drop constraint if exists locations_type_check;
alter table locations add constraint locations_type_check
    check (type in ('HOTEL', 'RESTAURANT', 'AIRPORT', 'PORT',
                    'APARTMENT', 'GUEST_HOUSE', 'HOSTEL', 'MALL', 'MARINA', 'ATTRACTION'));
