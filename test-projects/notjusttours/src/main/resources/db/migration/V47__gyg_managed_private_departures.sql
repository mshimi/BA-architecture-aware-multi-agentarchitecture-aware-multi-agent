-- GYG owns private inventory independently. Existing Sandbox offers remain in their namespace.
alter table gyg_private_departures drop constraint gyg_private_departures_environment_check;
alter table gyg_private_departures add constraint gyg_private_departures_environment_check
    check (environment in ('SANDBOX', 'CERTIFICATION', 'PRODUCTION'));
