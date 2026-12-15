-- Social-proof curation: the admin-set (fake) figures, keyed by excursion.
--
-- Deliberately NOT columns on live_excursions: a recompute re-mints that row (take-off-sale keeps the old
-- one as history and going live inserts a fresh one), so anything stored only there is lost on the next
-- price change. This table is the durable source the projection re-reads on every recompute.
create table excursion_social_proof_curation (
    excursion_id uuid not null,
    fake_booking_count integer not null,
    fake_review_count integer not null,
    fake_average_rating numeric(38,2),
    updated_at timestamp(6) with time zone not null,
    updated_by uuid,
    primary key (excursion_id)
);
