# Phase 1 — safety net

Continued from the Phase 0 audit. `main` is not modified. `ddl-auto` is unchanged. V1–V17 were not edited.

## Decisions taken from the audit

1. `h2`, `desktop`, and `freecloud` stay on `ddl-auto=update`. `production` stays on `validate`.
2. V18 adds only `billing_records.created_by`, `billing_lines.inventory_item_id`, and `billing_lines.quantity`, all nullable.
3. A new clinic database is the baseline script, Flyway baseline 13, then V14–V18. V1–V13 are not replayed on empty MySQL.
4. `pets.assigned_veterinarian_id` stays an unused `users.id`. No foreign key to `doctors`.
5. The double-book rule stays in `BayportService.validateVetAvailability`. No unique index on appointments.

## Backup before any migration

Run this on the clinic PC, against the local MySQL only. Put the password in a defaults file that is not committed and not printed. This was not executed here: this machine has no `mysql` or `mysqldump` client and no Docker.

`C:\Bayport\config\mysql-client.cnf` (not in git):

```ini
[client]
host=127.0.0.1
port=3306
user=bayport_app
password=REPLACE_ME
```

These are the same flags `BackupRules.mysqlDumpCommand` uses, plus `--result-file` so the dump is written as a file. The database name stays last.

```text
mysqldump --defaults-extra-file=C:\Bayport\config\mysql-client.cnf --single-transaction --routines --result-file=C:\Bayport\backups\bayport_db-pre-v18.sql bayport_db
```

`--single-transaction` needs the InnoDB tables this schema uses. It does not lock writers for the whole dump. The file contains clinic data. Do not commit it and do not copy it off the clinic PC.

## Restore check

Restore into the empty verify database named in `BAYPORT_BACKUP_VERIFY_DATABASE` (`bayport_restore_check`). Do not restore over `bayport_db` to test a dump. The app's import sends the SQL file on stdin to `mysql --defaults-extra-file=... <database>`.

```text
mysql --defaults-extra-file=C:\Bayport\config\mysql-client.cnf -e "CREATE DATABASE IF NOT EXISTS bayport_restore_check CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;"
cmd /c "mysql --defaults-extra-file=C:\Bayport\config\mysql-client.cnf bayport_restore_check < C:\Bayport\backups\bayport_db-pre-v18.sql"
```

The app user needs rights on `bayport_restore_check` for that check. That database is not the clinic database.

To put a known-good dump back into the clinic database, stop the Bayport server first, then load the file into `bayport_db` only when that restore is intended. The in-app restore on the Backups page already takes a safety backup and asks for the phrase `RESTORE`.

## What was added

| File | Purpose |
| --- | --- |
| `bayport-backend/src/main/resources/db/migration/V18__billing_pos_columns.sql` | Adds the three missing billing columns if they are absent |
| `bayport-backend/src/main/resources/db/rollback/V18__billing_pos_columns_rollback.sql` | Drops only those three columns |
| `BillingPosColumnsMigrationTest` | Checks the migration and rollback text |

V18 does not add a foreign key, a default, or a backfill. `billing.html` already shows `createdBy`. `assets/billing-checkout.js` already sends `inventoryItemId` and `quantity`. No API field was added or removed.

`h2` and `desktop` do not run Flyway. They already create these columns with `ddl-auto=update`. Production runs the baseline (when `users` is missing), then Flyway from V14. V18 is the next file that migrate will apply.

## Boot check

This machine has no MySQL server and no Docker, so the app was not started with `validate`. The check to run on the clinic PC, against an empty database that is not `bayport_db`:

1. Create an empty database, for example `bayport_schema_check`.
2. Start the backend with `spring.profiles.active=production`, `spring.jpa.hibernate.ddl-auto=validate`, and `SPRING_DATASOURCE_URL` pointed at that empty database.
3. `ClinicDatabaseBaseline` loads `mysql-clinic-schema.sql` and baselines Flyway at 13. Flyway then applies V14–V18. Hibernate validates. V1–V13 must not be the path: V9, V11, and V12 use `ADD COLUMN IF NOT EXISTS`, which MySQL rejects.

There is still no Testcontainers or `@SpringBootTest` suite. The existing tests do not boot the app. `BillingPosColumnsMigrationTest` only checks the SQL text.

`mvnw.cmd -q test` with Java 17: 28 test classes, 75 tests, 0 failures. That includes the three new V18 checks. It does not apply the migration to MySQL.

## Smoke check

1. Log in with MFA.
2. Add an owner and a pet.
3. Book an appointment.
4. Open a consultation and save a prescription.
5. Create a pending invoice and take a payment. Confirm “Created by” and the POS line quantity still save.
6. Adjust an inventory item.
7. Open reminders and the notification bell.

Screens that already use the three columns: `billing.html`, `assets/billing-checkout.js`, `dashboard.html`, `reports.html`, `pet-profile.html`, `pos.html`.
