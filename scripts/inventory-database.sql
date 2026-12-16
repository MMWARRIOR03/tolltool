-- Run with psql against the intended database. This only reads metadata and
-- aggregate row counts; counts can take time on large databases.
\set ON_ERROR_STOP on
BEGIN READ ONLY;

SELECT current_database() AS database_name, current_setting('server_version') AS server_version,
       to_regclass('public.flyway_schema_history') AS flyway_history;

SELECT extname, extversion FROM pg_extension ORDER BY extname;

SELECT table_name,
       (xpath('/row/c/text()', query_to_xml(format('SELECT count(*) AS c FROM %I.%I', table_schema, table_name),
                                             false, true, '')))[1]::text::bigint AS row_count
FROM information_schema.tables
WHERE table_schema = 'public' AND table_type = 'BASE TABLE' AND table_name <> 'spatial_ref_sys'
ORDER BY table_name;

SELECT table_name, column_name, data_type, udt_name, is_nullable
FROM information_schema.columns
WHERE table_schema = 'public' AND table_name <> 'spatial_ref_sys'
ORDER BY table_name, ordinal_position;

SELECT relation.relname AS table_name, constraint_row.conname,
       pg_get_constraintdef(constraint_row.oid) AS definition
FROM pg_constraint constraint_row
JOIN pg_class relation ON relation.oid = constraint_row.conrelid
JOIN pg_namespace namespace ON namespace.oid = relation.relnamespace
WHERE namespace.nspname = 'public' AND relation.relname <> 'spatial_ref_sys'
ORDER BY relation.relname, constraint_row.conname;

COMMIT;
