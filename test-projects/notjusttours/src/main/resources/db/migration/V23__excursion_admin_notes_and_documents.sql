-- Admin-only internal notes + document library per excursion. Never joined to any
-- supplier/customer read model; served only under /api/admin/**. No FK to excursions:
-- excursions are never hard-deleted (mirrors excursion_content_log_entries). Author/uploader
-- names are denormalized at write time — catalog cannot join the admins table across the
-- module boundary, and stale names on old rows are accepted (same as excursions.published_by).
create table excursion_admin_notes (
    id uuid not null,
    excursion_id uuid not null,
    body text not null,
    author_admin_id uuid not null,
    author_name varchar(255) not null,
    created_at timestamp(6) with time zone not null,
    primary key (id)
);
create index idx_excursion_admin_notes_excursion on excursion_admin_notes (excursion_id, created_at);

-- Documents reference bytes in the media module (media_id; access PRIVATE to the uploading
-- admin — MediaContentResolver serves PRIVATE to any admin, never supplier/customer).
-- filename/mime/size are denormalized for cheap list rendering without a media round-trip.
create table excursion_admin_documents (
    id uuid not null,
    excursion_id uuid not null,
    media_id uuid not null,
    filename varchar(255) not null,
    mime_type varchar(255) not null,
    size_bytes bigint not null,
    uploaded_by_admin_id uuid not null,
    uploader_name varchar(255) not null,
    created_at timestamp(6) with time zone not null,
    primary key (id)
);
create index idx_excursion_admin_documents_excursion on excursion_admin_documents (excursion_id, created_at);
