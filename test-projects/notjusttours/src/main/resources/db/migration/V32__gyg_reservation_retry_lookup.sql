-- Nonunique: changed option/departure/party and later attempts reuse the upstream reference.
create index ix_gyg_domain_reservations_remote
    on gyg_domain_reservations (environment, gyg_booking_reference, expires_at desc, id);
