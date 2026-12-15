-- SEO batch 3 (option 3): per-locale editorial readiness — flags, not revisions.
--
-- Excursions carry the locales an admin has approved for indexing beyond English (English is
-- implied and never stored). The effective ready set is approved ∩ structurally-complete
-- (content_languages), computed at read time, so content edits that break a translation
-- silently demote it instead of serving a stale approval.
alter table excursions add column approved_locales jsonb;

-- Static storefront pages get the same flags, one row per registered page key. No row means
-- "English only" once enforcement is on; rows are seeded by the pre-flip audit import.
create table page_locale_readiness (
    page_key varchar(64) not null,
    ready_locales jsonb,
    version bigint not null,
    updated_at timestamp(6) with time zone,
    updated_by uuid,
    primary key (page_key)
);
