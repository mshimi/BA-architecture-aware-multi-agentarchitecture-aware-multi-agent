-- Retained after permanent removal: an account ID must never become an unknown
-- guest ID that delayed events can write against. No email or name is stored.
create table iam_account_lifecycle (
    account_id uuid primary key,
    removed_at timestamptz
);

create function iam_track_account_creation()
returns trigger language plpgsql as $$
begin
    -- Deliberately no ON CONFLICT: a permanently removed UUID cannot be reused.
    insert into iam_account_lifecycle (account_id) values (new.id);
    return new;
end;
$$;

create trigger iam_track_account_creation
after insert on users
for each row execute function iam_track_account_creation();

-- Creating the users trigger also prevents concurrent account writes until
-- this migration commits, so the backfill and future inserts have no gap.
insert into iam_account_lifecycle (account_id)
select id from users;

create function iam_track_account_removal()
returns trigger language plpgsql as $$
begin
    update iam_account_lifecycle
    set removed_at = clock_timestamp()
    where account_id = old.id and removed_at is null;
    if not found then
        raise exception using
            errcode = '23514',
            message = 'Account lifecycle record is missing or already removed';
    end if;
    return old;
end;
$$;

create trigger iam_track_account_removal
before delete on users
for each row execute function iam_track_account_removal();

-- Cleanup must lock the users row and then this lifecycle row FOR UPDATE
-- before rechecking eligibility and business references.
-- Reference writers hold FOR SHARE until commit. Multiple writers can coexist;
-- cleanup waits for them, then performs its checks using READ COMMITTED.
create function iam_guard_account_references()
returns trigger language plpgsql as $$
declare
    payload jsonb := to_jsonb(new);
    account uuid;
    removal_time timestamptz;
begin
    -- Supports UUID columns, media's text owner, and promo customer UUID arrays.
    -- Sort multiple IDs so each invocation acquires its locks in a stable order.
    for account in
        select distinct v.raw_id::uuid
        from unnest(tg_argv) as a(column_name)
        cross join lateral jsonb_array_elements_text(
            case when jsonb_typeof(payload -> a.column_name) = 'array'
                then payload -> a.column_name
                else jsonb_build_array(payload -> a.column_name)
            end
        ) as v(raw_id)
        where v.raw_id ~*
            '^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$'
        order by 1
    loop
        select g.removed_at into removal_time
        from iam_account_lifecycle g
        where g.account_id = account
        for share;

        if found and removal_time is not null then
            raise exception using
                errcode = '23503',
                constraint = 'iam_account_not_removed',
                message = 'Account has been permanently removed';
        end if;
        -- No lifecycle row means a guest or external identifier, not a removed
        -- IAM account. Preserve the existing support for those identifiers.
    end loop;
    return new;
end;
$$;

create trigger iam_cleanup_guard
before insert or update of user_id on admins
for each row execute function iam_guard_account_references('user_id');

create trigger iam_cleanup_guard
before insert or update of user_id on excursion_visits
for each row execute function iam_guard_account_references('user_id');

create trigger iam_cleanup_guard
before insert or update of owner_id on cart_items
for each row execute function iam_guard_account_references('owner_id');

create trigger iam_cleanup_guard
before insert or update of owner_id on orders
for each row execute function iam_guard_account_references('owner_id');

create trigger iam_cleanup_guard
before insert or update of customer_id on customer_credit_accounts
for each row execute function iam_guard_account_references('customer_id');

create trigger iam_cleanup_guard
before insert or update of customer_id on credit_payout_requests
for each row execute function iam_guard_account_references('customer_id');

create trigger iam_cleanup_guard
before insert or update of owner_id on fulfilment_bookings
for each row execute function iam_guard_account_references('owner_id');

create trigger iam_cleanup_guard
before insert or update of user_id on customer_favorites
for each row execute function iam_guard_account_references('user_id');

create trigger iam_cleanup_guard
before insert or update of owner_id on reviews
for each row execute function iam_guard_account_references('owner_id');

create trigger iam_cleanup_guard
before insert or update of owner_user_id on media
for each row execute function iam_guard_account_references('owner_user_id');

create trigger iam_cleanup_guard
before insert or update of owner_user_id on media_staging
for each row execute function iam_guard_account_references('owner_user_id');

create trigger iam_cleanup_guard
before insert or update of customer_ids on promo_codes
for each row execute function iam_guard_account_references('customer_ids');

create trigger iam_cleanup_guard
before insert or update of customer_id on promo_code_redemptions
for each row execute function iam_guard_account_references('customer_id');

create trigger iam_cleanup_guard
before insert or update of recipient_id on customer_notifications
for each row execute function iam_guard_account_references('recipient_id');

create trigger iam_cleanup_guard
before insert or update of user_id, created_by on support_tickets
for each row execute function iam_guard_account_references('user_id', 'created_by');

create trigger iam_cleanup_guard
before insert or update of author_user_id on support_ticket_messages
for each row execute function iam_guard_account_references('author_user_id');

-- Disposable signup rows must not be recreated after permanent removal either.
create trigger iam_cleanup_guard
before insert or update of user_id on customer_profiles
for each row execute function iam_guard_account_references('user_id');

create trigger iam_cleanup_guard
before insert or update of user_id on tokens
for each row execute function iam_guard_account_references('user_id');

create trigger iam_cleanup_guard
before insert or update of user_id on user_credentials
for each row execute function iam_guard_account_references('user_id');
