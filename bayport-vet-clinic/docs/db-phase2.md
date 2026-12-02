# Phase 2 — data-quality checks

`db/checks/orphans.sql` only reports. It does not update, delete, or add constraints.

It was not executed. This machine has no MySQL server, and no row counts were invented. A count of zero is the only result that clears a foreign key. Any count above zero stops that relationship until someone looks at the ids on a copy of the data.

## How to run it

Use the same defaults file as the backup, against a restored copy (`bayport_restore_check`), not against the live clinic database while staff are working:

```text
cmd /c "mysql --defaults-extra-file=C:\Bayport\config\mysql-client.cnf bayport_restore_check < C:\path\to\db\checks\orphans.sql"
```

The script expects the baseline plus V14–V18, including `owners.deleted` and `appointments.deleted`.

## What each count means

| Count | Cleanup, only after the count is known |
| --- | --- |
| `missing` parent | Do not add that foreign key. Keep the row. Decide later whether the id is wrong or the parent was hard-deleted. |
| soft-deleted parent | The parent row still exists. A `RESTRICT` foreign key can still be added. No row change. |
| `assigned_veterinarian_id set` | The app does not read this column. Non-zero means something wrote it. Still no foreign key to `doctors`. |
| `not in doctors` | Informational. The entity comment says `users.id`. The blocking check is `missing user`. |
| duplicate groups | No unique index until the groups are resolved. MySQL unique indexes still allow many NULLs. Blank strings count as duplicates here. |
| double-booked vet slots | Same rule as `findOverlappingAppointments`: same vet, date, and time, excluding `Cancelled` and soft-deleted rows. No unique index in this phase. |
| negative quantity | Report only. A check constraint waits until this count is zero and MySQL is 8.0.16 or newer. |
| password not bcrypt | Do not rewrite hashes in bulk. A later login can hash, or the account can be forced through `must_change_password`. Both `password` and `password_hash` are reported. |
| billing amount mismatch or incomplete | Report only. Totals stay application-owned until a later design. |

## Verification

`mvnw.cmd -q test` with Java 17: 29 test classes, 76 tests, 0 failures. `OrphanCheckScriptTest` checks that the file is a SELECT report and names each check. It does not run the SQL.

## Not done

No orphan ids were listed, because listing them requires a database. No cleanup SQL was written.
