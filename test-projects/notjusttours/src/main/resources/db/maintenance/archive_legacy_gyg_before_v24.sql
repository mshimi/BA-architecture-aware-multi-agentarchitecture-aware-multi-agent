-- Manual local recovery only. Not a Flyway migration and never an application startup callback.
-- Archive the retired pre-V24 GYG tables without changing data or the Flyway ledger.
-- Run with the application stopped, using psql -X -v ON_ERROR_STOP=1 -f this-file.sql.
DO $recovery$
DECLARE
    names text[] := ARRAY['gyg_availability_pushes', 'gyg_reservations', 'gyg_bookings', 'gyg_products'];
    table_name text;
    archive_schema constant text := 'gyg_legacy_before_v24';
    applied_rank integer;
BEGIN
    PERFORM set_config('lock_timeout', '5s', true);
    IF to_regclass('public.flyway_schema_history_v2') IS NULL THEN
        RAISE EXCEPTION 'Expected public.flyway_schema_history_v2; no changes made';
    END IF;
    LOCK TABLE public.flyway_schema_history_v2 IN SHARE ROW EXCLUSIVE MODE;
    SELECT max(installed_rank) INTO applied_rank
        FROM public.flyway_schema_history_v2 WHERE version = '23' AND success;
    IF applied_rank IS NULL OR EXISTS (
        SELECT 1 FROM public.flyway_schema_history_v2
        WHERE NOT success OR installed_rank > applied_rank
    ) THEN
        RAISE EXCEPTION 'Recovery requires successful history through V23 only; no changes made';
    END IF;

    IF to_regnamespace(archive_schema) IS NOT NULL THEN
        IF NOT EXISTS (SELECT 1 FROM unnest(names) AS n(name)
                       WHERE to_regclass(format('public.%I', name)) IS NOT NULL)
           AND NOT EXISTS (SELECT 1 FROM unnest(names) AS n(name)
                           WHERE to_regclass(format('%I.%I', archive_schema, name)) IS NULL) THEN
            RAISE NOTICE 'Legacy tables are already archived; restart the application to run Flyway';
            RETURN;
        END IF;
        RAISE EXCEPTION 'Archive schema already exists in an unexpected state; no changes made';
    END IF;

    FOREACH table_name IN ARRAY names LOOP
        IF NOT EXISTS (
            SELECT 1 FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace
            WHERE n.nspname = 'public' AND c.relname = table_name AND c.relkind = 'r'
        ) THEN
            RAISE EXCEPTION 'Expected legacy table public.%; no changes made', table_name;
        END IF;
        EXECUTE format('LOCK TABLE public.%I IN ACCESS EXCLUSIVE MODE', table_name);
    END LOOP;

    IF EXISTS (
        SELECT 1 FROM pg_constraint fk
        JOIN pg_class referenced ON referenced.oid = fk.confrelid
        JOIN pg_namespace ns ON ns.oid = referenced.relnamespace
        WHERE fk.contype = 'f' AND ns.nspname = 'public' AND referenced.relname = ANY(names)
          AND fk.conrelid NOT IN (
              SELECT c.oid FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace
              WHERE n.nspname = 'public' AND c.relname = ANY(names)
          )
    ) THEN
        RAISE EXCEPTION 'Another table references the legacy GYG tables; manual investigation required';
    END IF;

    EXECUTE format('CREATE SCHEMA %I', archive_schema);
    FOREACH table_name IN ARRAY names LOOP
        -- PostgreSQL also moves each table's indexes and owned sequences, freeing V24's index names.
        EXECUTE format('ALTER TABLE public.%I SET SCHEMA %I', table_name, archive_schema);
    END LOOP;
    RAISE NOTICE 'Four legacy GYG tables archived. No data or Flyway history was deleted or rewritten.';
END
$recovery$;
