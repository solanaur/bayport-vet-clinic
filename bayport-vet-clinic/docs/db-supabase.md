# Supabase schema

The local clinic database stays the H2 file. This script is a separate, empty PostgreSQL copy of that schema for Supabase.

This machine has no Supabase URL, username, or password, and no `psql` client, so the script was not run against a cloud project. No local rows were copied.

## What it creates

`bayport-backend/src/main/resources/db/supabase/schema.sql` creates the 31 clinic tables in `public`, the foreign keys the JPA entities already declare, and the same lookup indexes as the MySQL V19 migration. Clinical notes are `TEXT`. Billing has `created_by`, `inventory_item_id`, and `quantity`.

`date`, `time`, and `timestamp` are quoted because those words are reserved in PostgreSQL.

The script then turns on row level security and removes table privileges from the public Supabase API roles. The clinic app connects as the database owner, which still reads and writes. The anon and authenticated API keys do not.

## How to apply it

1. Open the Supabase project, then SQL Editor, then New query.
2. Paste the full contents of `schema.sql`.
3. Run it once on a database that does not already have these tables.
4. Leave the local app on the H2 profile. Point it at Supabase only when you have the real connection values and choose to start with `--spring.profiles.active=freecloud`.

The freecloud profile reads `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, and `SPRING_DATASOURCE_PASSWORD`. Flyway stays off on that profile. Hibernate `update` can add later columns, and it will not remove these tables.

## Not in this script

- No starter users, pets, inventory, or email templates. The app seeds those on its own first start when the users table is empty.
- No extra foreign keys, unique indexes, or check constraints beyond what the entities already map. Those still wait on the orphan counts.
- The October H2 backup was not changed.

`mvnw.cmd -q test` with Java 17: 32 test classes, 82 tests, 0 failures.
