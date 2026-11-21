# Phase 1 — safety net

Continued from the Phase 0 audit without a further stop. `main` is not modified. `ddl-auto` is unchanged.

## Decisions taken from the audit

1. `h2`, `desktop`, and `freecloud` stay on `ddl-auto=update`. `production` stays on `validate`.
2. V18 adds only `billing_records.created_by`, `billing_lines.inventory_item_id`, and `billing_lines.quantity`, all nullable.
3. A new clinic database is the baseline script, Flyway baseline 13, then V14–V18. V1–V13 are not replayed on empty MySQL.
4. `pets.assigned_veterinarian_id` stays an unused `users.id`. No foreign key to `doctors`.
5. The double-book rule stays in `BayportService.validateVetAvailability`. No unique index on appointments.

## Backup before any migration

Run this on the clinic PC, against the local MySQL only. Put the password in a defaults file that is not committed and not printed.

`C:\Bayport\config\mysql-client.cnf` (not in git):

```ini
[client]
host=127.0.0.1
port=3306
user=bayport_app
password=REPLACE_ME
```

Backup `bayport_db` to a file outside the application folder:

```text
mysqldump --defaults-extra-file=C:\Bayport\config\mysql-client.cnf --single-transaction --routines --triggers --events --default-character-set=utf8mb4 --result-file=C:\Bayport\backups\bayport_db-pre-v18.sql bayport_db
```

`--single-transaction` needs the InnoDB tables this schema uses. It does not lock writers for the whole dump. The file contains clinic data. Do not commit it and do not copy it off the clinic PC.

## Restore check

Restore into the empty verify database named in `BAYPORT_BACKUP_VERIFY_DATABASE` (`bayport_restore_check`). Do not restore over `bayport_db` to test a dump.

```text
mysql --defaults-extra-file=C:\Bayport\config\mysql-client.cnf -e "CREATE DATABASE IF NOT EXISTS bayport_restore_check CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;"
mysql --defaults-extra-file=C:\Bayport\config\mysql-client.cnf bayport_restore_check -e "source C:/Bayport/backups/bayport_db-pre-v18.sql"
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

## Boot check

This machine had no `java` on `PATH` when Phase 1 started. The validate boot is: empty MySQL database, production profile, baseline, then V14–V18, with `spring.jpa.hibernate.ddl-auto=validate`. Replaying V1–V13 on empty MySQL is not the check. V9, V11, and V12 use `ADD COLUMN IF NOT EXISTS`, which MySQL rejects.

## Smoke check

1. Log in with MFA.
2. Add an owner and a pet.
3. Book an appointment.
4. Open a consultation and save a prescription.
5. Create a pending invoice and take a payment. Confirm “Created by” and the POS line quantity still save.
6. Adjust an inventory item.
7. Open reminders and the notification bell.

Screens that already use the three columns: `billing.html`, `assets/billing-checkout.js`, `dashboard.html`, `reports.html`, `pet-profile.html`, `pos.html`.
