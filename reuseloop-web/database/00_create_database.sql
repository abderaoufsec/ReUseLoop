-- ReUseLoop database and application-role initialization
--
-- Run ONCE as a PostgreSQL administrator (for example the postgres role)
-- while connected to the postgres database:
--
--   psql -U postgres -h localhost -p 5432 -d postgres \
--        -v ON_ERROR_STOP=1 -f database/00_create_database.sql
--
-- The script prompts for the new application password through psql's
-- \password command. Do not put a real password in this file.
--
-- If the role or database already exists, skip the corresponding statement.

\set ON_ERROR_STOP on

CREATE ROLE reuseloop_app LOGIN;
\password reuseloop_app

CREATE DATABASE reuseloop
    OWNER reuseloop_app
    ENCODING 'UTF8'
    TEMPLATE template0;

ALTER DATABASE reuseloop SET timezone TO 'UTC';

REVOKE ALL ON DATABASE reuseloop FROM PUBLIC;
GRANT CONNECT ON DATABASE reuseloop TO reuseloop_app;

\connect reuseloop

REVOKE ALL ON SCHEMA public FROM PUBLIC;
GRANT USAGE, CREATE ON SCHEMA public TO reuseloop_app;
