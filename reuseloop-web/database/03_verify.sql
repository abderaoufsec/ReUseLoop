-- ReUseLoop schema verification queries
-- These are read-only checks intended for manual inspection after applying
-- 01_schema.sql and 02_seed_categories.sql.

\set ON_ERROR_STOP on

\echo 'Tables in the public schema:'
SELECT table_name
FROM information_schema.tables
WHERE table_schema = 'public'
  AND table_type = 'BASE TABLE'
ORDER BY table_name;

\echo 'Reservation indexes (the active-reservation unique index is required):'
SELECT indexname, indexdef
FROM pg_indexes
WHERE schemaname = 'public'
  AND tablename = 'reservations'
ORDER BY indexname;

\echo 'Foreign keys:'
SELECT conrelid::regclass AS table_name,
       conname,
       pg_get_constraintdef(oid) AS definition
FROM pg_constraint
WHERE connamespace = 'public'::regnamespace
  AND contype = 'f'
ORDER BY conrelid::regclass::text, conname;

\echo 'Seeded categories:'
SELECT id, name, slug
FROM categories
ORDER BY name;
