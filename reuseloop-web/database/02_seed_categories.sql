/* ReUseLoop initial category seed data */
-- Safe to re-run: existing slugs are left unchanged.
--
-- Run after 01_schema.sql:
--   psql -U reuseloop_app -h localhost -p 5432 -d reuseloop \
--        -v ON_ERROR_STOP=1 -f database/02_seed_categories.sql

\set ON_ERROR_STOP on
BEGIN;

INSERT INTO categories (name, slug, description) VALUES
    ('Books', 'books', 'Textbooks, course readings, novels and other printed material.'),
    ('Electronics', 'electronics', 'Laptops, calculators, chargers, cables and small devices.'),
    ('Lab Equipment', 'lab-equipment', 'Reusable laboratory tools, kits and measurement equipment.'),
    ('Accessories', 'accessories', 'Bags, cases, adapters and other useful accessories.'),
    ('Stationery', 'stationery', 'Pens, notebooks, folders and other study supplies.'),
    ('Furniture', 'furniture', 'Small furniture and dormitory items suitable for reuse.'),
    ('Other', 'other', 'Reusable items that do not fit another category.')
ON CONFLICT (slug) DO NOTHING;

COMMIT;
