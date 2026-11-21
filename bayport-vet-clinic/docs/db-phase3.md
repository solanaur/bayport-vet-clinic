# Phase 3 — indexes

V19 adds indexes only. It does not change columns, constraints, or rows. Existing index names are left in place. No table was dropped.

## Added

| Index | Why |
| --- | --- |
| `appointments (date, vet)` | `findByDate` filters on `date`. The V15 index is `(vet, date)` and does not serve that query. |
| `appointments (pet_id)` | `findByPetId` and `deleteByPetId`. |
| `reminder (sent, date)` | Due reminders filter `sent = false` and then `date`. That column order matches the predicate. |
| `notifications (user_id, is_read)` | Unread bell. Created as `idx_notifications_user_read` only when `idx_notifications_user_is_read` is also absent, so a database that ran V2 does not get a second copy. |
| `audit_log (timestamp)` | Activity page sorts with `Sort.by("timestamp")`. |
| `data_access_log (timestamp)` | Same sort. |
| `mfa_code (user_id, expires_at)` | Open-code lookup filters the user and `expires_at`. The foreign key already indexes `user_id` alone. |

## Skipped

| Requested | Why |
| --- | --- |
| `appointments (vet, date)` | Already `idx_appointments_vet_date` from V15. |
| `pets (owner_id)` | Already `idx_pets_owner` from V15. |
| `pets (name)` | Search is `LIKE '%value%'`. A btree index is not used. |
| `pets (microchip)` | No query filters on it. A unique index is a later phase, after the duplicate check. |
| `billing_records (status, issued_at)` | Billing loads every invoice and filters in Java. |
| `billing_records (owner_id)` | No query filters on it. |
| `billing_records (pet_id)` | Already `idx_billing_pet` from V15. |
| `audit_log (entity_name, entity_id)` | No query filters on those columns. |
| `data_access_log (entity_name, entity_id)` | No query filters on those columns. |

`findByVet` wraps the column in `LOWER(TRIM(...))`, so none of these indexes serve that query.

No API response changed. Rollback is `db/rollback/V19__lookup_indexes_rollback.sql`. It does not drop `idx_notifications_user_is_read`.

The `freecloud` profile turns Flyway off and builds the Supabase schema from the same JPA entities (`ddl-auto=update`). V19 therefore runs on clinic MySQL, not on that Postgres database. The queries still work there without these indexes.

## Tables checked, none removed

Every table in the baseline and in V13–V18 has a JPA entity, and that entity is read or written by a service the clinic app and the cloud profile both load. Dropping one would break a screen or make production `validate` fail, and the cloud profile would create it again on the next boot.

| Table | Still used by |
| --- | --- |
| `users`, `roles`, `user_roles` | Login, user admin |
| `owners`, `pets`, `doctors` | Pet records, appointment vet list |
| `appointments`, `consultations`, `procedures` | Booking and consultations |
| `medications`, `procedure_medications` | Procedure medication API and pet hard-delete |
| `prescriptions` | Prescriptions and consultations |
| `billing_records`, `billing_lines`, `sales`, `sale_lines` | Billing and checkout |
| `inventory_items`, `inventory_sku_suppression` | Inventory and catalog merge |
| `reminder` | Reminder screens and the scheduler |
| `pet_medical_records` | Medical history |
| `notifications` | Header bell |
| `mfa_code`, `mfa_recovery_codes`, `login_lockouts`, `auth_rate_events` | Login and MFA |
| `email_template` | Reminder and pet-profile template picker, seeded at startup |
| `print_jobs` | Receipt printing in the browser and the desktop print agent |
| `operation_logs`, `audit_log`, `data_access_log` | Activity log screen |
| `backup_runs` | Backups page, including cloud startup of the same entity |

## Verification

`mvnw.cmd -q test` with Java 17: 30 test classes, 78 tests, 0 failures. The new test checks the index names and that V19 does not drop anything. It does not connect to MySQL.

## Smoke check

Book an appointment, open the calendar for one day, open a pet’s appointments, open the notification bell, open activity logs, and send a login code. Those screens should behave as they do today.
