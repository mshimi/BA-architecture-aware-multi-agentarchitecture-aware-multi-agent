-- Customer details read retained evidence by account, within the existing 90-day bound.
create index ix_registration_attempts_user_time
    on registration_attempts(user_id, occurred_at desc, id desc) where user_id is not null;
