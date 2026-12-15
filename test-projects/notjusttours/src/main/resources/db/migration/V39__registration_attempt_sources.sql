alter table registration_attempts
    add column source varchar(16) not null default 'EMAIL'
    check (source in ('EMAIL', 'GOOGLE', 'APPLE', 'FACEBOOK'));

alter table registration_attempts
    drop constraint registration_attempts_outcome_check;

alter table registration_attempts
    add constraint registration_attempts_outcome_check
    check (outcome in
        ('CREATED', 'SIGNED_IN', 'RATE_LIMITED', 'REJECTED', 'INVALID', 'ERROR', 'OTHER'));

create index ix_registration_attempts_source
    on registration_attempts (source, occurred_at desc);
