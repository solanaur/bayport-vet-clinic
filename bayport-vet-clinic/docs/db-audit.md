# Database audit (Phase 0)

Read-only discovery on commit `dfe78a1` (5 Nov 2026, “Fix overlapping inputs, sidebar hide/show, backups, and checkout hangs”). That commit is the newest one on GitHub. It is `origin/main` (`32156d5`, 3 Nov 2026) plus one commit. No entity, migration, API field, or frontend response shape was changed for this audit. No database was queried, so orphan counts and live row shapes are unknown.

`main` was not moved. The earlier local database work remains on `db-hardening-previous` (`48d8abe`) and is not part of this branch.

Stop here. Do not start Phase 1 until this document is approved.

## 1. Hibernate `ddl-auto` (do not change yet)

| Profile | File | `ddl-auto` | Flyway |
| --- | --- | --- | --- |
| default (base) | `bayport-backend/src/main/resources/application.properties` | **`update`** | enabled, `baseline-on-migrate=true`, repair-before-migrate |
| active default | same file, `spring.profiles.active=${SPRING_PROFILES_ACTIVE:h2}` | inherited, then overridden | overridden by the `h2` profile |
| `h2` | `application-h2.properties` | **`update`** | disabled |
| `desktop` | `application-desktop.properties` | **`update`** | disabled |
| `freecloud` | `application-freecloud.properties` | **`update`** | disabled |
| `production` | `application-production.properties` | **`validate`** | enabled, `baseline-on-migrate=false` |

`production` is the only profile that matches the rule (`validate`). The others let Hibernate add columns. That is why the desktop app can boot while a production MySQL database built only from the SQL files cannot, once Hibernate validates the three missing columns in section 4.

This audit does not change any of those settings. Changing `update` to `validate` on `h2` or `desktop` would change how those profiles create columns. Approval is required before that change.

## 2. What the newest commit changed

`dfe78a1` does not add a table or a column. Compared with `main` it:

- Stages an H2 restore and asks for a restart instead of telling the operator to swap the database file by hand (`ClinicBackupService`). The `backup_runs` table is unchanged.
- Broadcasts a sale only after the database commit, so a dropped sales-screen connection cannot roll back checkout (`SalesService`). `sales` and `sale_lines` are unchanged.
- Adjusts layout, the sidebar, and backup-page copy. No API field name changed.

Schema findings below are therefore the same shape as `main`, checked again on this commit.

## 3. What the schema actually is

The checked-in baseline is `bayport-backend/src/main/resources/db/baseline/mysql-clinic-schema.sql`. Its header says it matches the schema after Flyway V13. `ClinicDatabaseBaseline` applies that file only when both `users` and `flyway_schema_history` are absent, then baselines Flyway at version 13. Later files still run.

**V14 through V17 already exist.** They must not be edited. The next new migration, if one is approved, is **V18**.

| Version | File | What it adds |
| --- | --- | --- |
| V14 | `V14__backup_runs.sql` | `backup_runs` |
| V15 | `V15__records_recovery_and_indexes.sql` | soft-delete columns, `pets.record_status`, inventory batch/expiry, four indexes |
| V16 | `V16__opt_out_voids_and_stock_version.sql` | `owners.reminder_opt_out`, invoice void columns, `inventory_items.version` |
| V17 | `V17__inventory_consumable_sku.sql` | `inventory_items.consumable_sku` |

V17 is `ALTER TABLE ... ADD COLUMN` with no existence check. If Hibernate `ddl-auto=update` already created `consumable_sku`, a later Flyway run of V17 fails on MySQL.

### V1–V13 cannot be replayed on a clean MySQL database

V9, V11, and V12 use `ADD COLUMN IF NOT EXISTS`, which MySQL rejects. A new clinic database is not built by running V1 then V13. It is built by the baseline script, a Flyway baseline at 13, then V14–V17.

Phase 1 item “run migrations V1 to V13 on a clean DB” will fail on MySQL if it is taken literally. The supported boot path is baseline + V14–V17 with `ddl-auto=validate`. That path still fails today for the reason in section 4.

Two histories also disagree on indexes:

- A database that actually ran V2 has `idx_notifications_user_id` and `idx_notifications_user_is_read`. The baseline `notifications` table has neither, and it has no foreign key on `user_id`. V2 declared that foreign key.
- A database that actually ran V11 has `idx_consultations_pet`, `idx_consultations_date`, `idx_billing_lines_invoice`, and `idx_billing_lines_consultation`. The baseline tables do not.

V13 widens `users.totp_secret` to `VARCHAR(512)`. V12, if it were applied, would have created `VARCHAR(64)`. The baseline column is `VARCHAR(512)`, which matches the entity.

## 4. Project map

Backend root: `bayport-vet-clinic/bayport-backend`. Frontend is static HTML plus `assets/api.js`. There is no separate SPA framework.

### Persistence

32 JPA types under `com.bayport.entity`. `MedicalRecordType` and `ReminderType` are enums, not tables. 30 Spring Data repositories under `com.bayport.repository`. No repository method uses `nativeQuery`. Queries are JPQL or derived method names.

| Table | Entity | Repository | Main service | Controller | Frontend |
| --- | --- | --- | --- | --- | --- |
| `users`, `roles`, `user_roles` | `User`, `Role` | `UserRepository`, `RoleRepository` | `BayportService`, `DataInitializer` | `AuthController`, `UserAccountController` | `login.html`, `manage-users.html`, `assets/app.js` |
| `owners` | `Owner` | `OwnerRepository` | `OwnerService` | `OwnerController` | `pet-records.html`, `dashboard.html` |
| `pets` | `Pet` | `PetRepository` | `PetService`, `BayportService` | `ApiControllers` | `pet-records.html`, `pet-profile.html`, `dashboard.html` |
| `doctors` | `Doctor` | `DoctorRepository` | `DoctorService`, `BayportService.syncUserToDoctor` | `DoctorController` | `appointments.html`, `assets/app.js` |
| `appointments` | `Appointment` | `AppointmentRepository` | `BayportService` | `ApiControllers` | `appointments.html`, `appointments-calendar.html`, `consultations.html` |
| `consultations` | `Consultation` | `ConsultationRepository` | `ConsultationService` | `ConsultationController` | `consultations.html` |
| `procedures` | `Procedure` | `ProcedureRepository` | `BayportService` | `ApiControllers` (`/pets/{id}/procedures`) | `pet-profile.html`, `assets/app.js` |
| `medications`, `procedure_medications` | `Medication`, `ProcedureMedication` | matching repositories | `ProcedureMedicationService` | `MedicationController` | procedure/Rx screens |
| `prescriptions` | `Prescription` | `PrescriptionRepository` | `BayportService` | `ApiControllers` | `prescriptions.html`, `assets/rx-registry.js`, `assets/rx-pad-editor.js`, `consultations.html` |
| `billing_records`, `billing_lines` | `BillingRecord`, `BillingLine` | matching repositories | `BillingService`, `PosService` | `BillingController` | `billing.html`, `assets/billing-checkout.js`, `dashboard.html`, `reports.html`, `pet-profile.html` |
| `sales`, `sale_lines` | `Sale`, `SaleLine` | matching repositories | `PosService`, `SalesService` | `SalesController` | `pos.html`, `billing.html`, `reports.html` |
| `inventory_items` | `InventoryItem` | `InventoryItemRepository` | `InventoryService` | `InventoryController` | `inventory.html`, `assets/billing-checkout.js` |
| `inventory_sku_suppression` | `InventorySkuSuppression` | `InventorySkuSuppressionRepository` | inventory catalog | inventory merge | `inventory.html` |
| `reminder` | `Reminder` (no `@Table`; default name `reminder`) | `ReminderRepository` | `VaccineReminderService`, `ReminderScheduler` | `ReminderController` | `reminders.html`, `reminders-calendar.html`, `pet-profile.html` |
| `pet_medical_records` | `PetMedicalRecord` | `PetMedicalRecordRepository` | `PetMedicalRecordService` | `PetMedicalRecordController` | `assets/medical-history.js`, `pet-records.html` |
| `notifications` | `Notification` | `NotificationRepository` | `NotificationService` | `NotificationController` | `assets/app-header.js` |
| `mfa_code` | `MfaCode` | `MfaCodeRepository` | `MfaService` | `AuthController`, `UserAccountController` | `login.html` |
| `mfa_recovery_codes` | `MfaRecoveryCode` | `MfaRecoveryCodeRepository` | `RecoveryCodeService` | auth flows | login recovery |
| `login_lockouts` | `LoginLockout` | `LoginLockoutRepository` | `LoginAttemptService` | login | `login.html` |
| `auth_rate_events` | `AuthRateEvent` | `AuthRateEventRepository` | `JpaRateEventStore` | login | `login.html` |
| `audit_log` | `AuditLog` | `AuditLogRepository` | `AuditLogService` | `AuditLogController` | `activity-logs.html` |
| `data_access_log` | `DataAccessLog` | `DataAccessLogRepository` | `DataAccessLogService` | `DataAccessLogController`, `AuditLogController` | `activity-logs.html` |
| `operation_logs` | `OperationLog` | `OperationLogRepository` | operation logging | `AuditLogController` | `activity-logs.html` |
| `backup_runs` | `BackupRun` | `BackupRunRepository` | `ClinicBackupService` | `BackupController` | `backups.html` |
| `email_template` | `EmailTemplate` | `EmailTemplateRepository` | `EmailTemplateService` | `EmailTemplateController` | reminder/email screens |
| `print_jobs` | `PrintJob` | `PrintJobRepository` | `PrintJobService` | `PrintJobController` | receipt printing |

DTOs that cross the API for these flows: `LoginRequest`, `MfaVerifyRequest`, `CreateUserRequest`, `AppointmentRequest`, `ConsultationCreateRequest`, `ConsultationServiceRequest`, `ConsultationSaveResponse`, `ReminderDTO`, `PendingCartRequest`, `PosCheckoutRequest`, `PosLineRequest`, `PosCheckoutResponse`, `PosReceiptDto`, report DTOs. Most clinical reads return the JPA entity itself, so a new column becomes a new JSON field as soon as the entity has it. `billing.html` already reads `createdBy`. `billing-checkout.js` already sends `inventoryItemId` and `quantity` on POS lines. `inventory.html` already sends `consumableSku`.

### Tests today

27 test classes. All are plain unit tests. None use `@SpringBootTest`, `@DataJpaTest`, or Testcontainers. They do not boot the app and they do not apply Flyway.

## 5. Entity versus SQL

Compared JPA fields with the baseline plus V14–V17. Naming is Spring’s camelCase-to-snake_case strategy.

### Columns in code that are not in any SQL file

These three are written by the running app. On `h2` and `desktop`, `ddl-auto=update` creates them, so those profiles work. On `production`, `ddl-auto=validate` will refuse to start until the columns exist.

| Column | Entity | Who writes it | Frontend |
| --- | --- | --- | --- |
| `billing_records.created_by` VARCHAR(120) | `BillingRecord.createdBy` | `BillingService.create`, `PosService.savePending` | `billing.html` shows “Created by” |
| `billing_lines.inventory_item_id` | `BillingLine.inventoryItemId` | `PosService.savePending` | `assets/billing-checkout.js` sends `inventoryItemId` |
| `billing_lines.quantity` | `BillingLine.quantity` | `PosService.savePending` | `assets/billing-checkout.js` sends `quantity` |

Proposed fix, only after approval: one additive V18 migration that adds these three nullable columns. No backfill is required for old rows. Rollback is `DROP COLUMN` of those three only, and only if nothing has started depending on stored values. Do not drop them after the desktop app has saved invoices into them.

### Columns that match

Every other mapped column in the entities listed in section 4 is present in the baseline or in V14–V17, including soft-delete columns, `record_status`, `reminder_opt_out`, void columns, `inventory_items.version`, `batch_no`, `expiry_date`, and `consumable_sku`.

### Relationships that are not foreign keys

The SQL files declare foreign keys only for:

- `user_roles` → `users`, `roles`
- `procedure_medications` → `procedures`, `medications`
- `billing_lines.billing_record_id` → `billing_records`
- `sale_lines.sale_id` → `sales`
- `mfa_code.user_id` → `users`
- `mfa_recovery_codes.user_id` → `users`

V2 also declared `notifications.user_id` → `users`, but the baseline table does not. Every other id column is a plain `BIGINT` with no database foreign key. Several entities also map the same column twice: a writable `Long` plus a read-only `@ManyToOne` (`insertable=false, updatable=false`). That pattern is on `pets.owner_id`, `appointments.pet_id`, and `prescriptions.pet_id`. `procedures.pet_id` is a real writable `@ManyToOne`.

### `pets.assigned_veterinarian_id` does not point at `doctors`

The field comment in `Pet.java` says the value is `users.id`. No service, repository query, or frontend file reads or writes `assignedVeterinarianId`. Vet assignment that the UI actually uses is the string `appointments.vet` and `consultations.vet`. `doctors` is a separate table filled by `BayportService.syncUserToDoctor`, matched on full name, not on this column.

Do not add a foreign key from `assigned_veterinarian_id` to `doctors` unless that comment is wrong. Confirm the intended target before Phase 4.

### Type notes (not mismatches)

- Flag columns are MySQL `BIT(1)`. Java uses `Boolean` or `boolean`. `Reminder.sent` and `Reminder.autoGenerated` are primitive `boolean`, so Hibernate treats them as not null. The baseline columns are already `NOT NULL`.
- `BillingRecord.status` is an enum stored as a string. Values in code are `PENDING`, `PAID`, `VOID`.
- `procedures.notes` and the medical-record text fields (`description`, `diagnosis`, `treatment_plan`, `test_results`) are `VARCHAR(255)` in both the entity (default length) and the baseline. Widening them to `TEXT` later is additive. Shrinking anything is not.
- `prescriptions.notes` is `VARCHAR(2000)` in both places. `consultations.notes` is `VARCHAR(4000)` in both places.
- `appointments.time`, `pets.weight`, `pets.age`, and `prescriptions.days_supply` are strings or a loose integer, matching the schema. Changing their types is a Phase 7 design item, not a current mismatch.

### Delete behavior the foreign-key phase has to respect

Soft delete (row stays, `deleted=true`) is the normal path for pets, owners, appointments, prescriptions, and invoices.

Hard delete still exists:

- Recycle bin permanently deletes a pet only after deleting that pet’s appointments, prescriptions, and procedures (`RecycleBinController`).
- `BayportService` also has a hard pet wipe that deletes prescriptions, appointments, procedure-medications, and procedures first.
- Owner delete in `OwnerService.delete` is a soft delete, and it refuses when any pet has that `owner_id` or any appointment’s **owner name string** equals the owner’s full name.
- User delete removes MFA rows, then deletes the user. Notifications are not deleted first. A new `notifications.user_id` foreign key with `RESTRICT` would make user delete fail while notifications exist.
- Admins can `DELETE` rows in `audit_log`, `operation_logs`, and `data_access_log` (`AuditLogController`). An append-only grant would break that screen.
- Inventory, doctors, and reminders are hard-deleted from their screens.

`ON DELETE CASCADE` on clinical or billing tables would hide those checks. `RESTRICT` matches the current guards only where the code already deletes or blocks the child first.

## 6. Usage map for the columns later phases would touch

No JPQL string-concatenates user input into SQL. Filters below are repository methods or in-memory `findAll()` streams.

### Owners, pets, doctors

| Column | Queries | Services | API | Screens |
| --- | --- | --- | --- | --- |
| `pets.owner_id` | `PetRepository.findByOwnerId` | `OwnerService.delete` counts pets in memory; `BillingService.enrichFromPet` copies it onto the invoice | `GET/POST/PUT /api/pets`, `GET/DELETE /api/owners` | `pet-records.html`, `pet-profile.html`, `dashboard.html` |
| `pets.owner_name` | none by column; returned on the pet | pet create/update | same pet API | pet screens show the owner name string |
| `pets.name` | `findByNameContainingIgnoreCaseAndDeletedFalse` (`LIKE`, both sides) | pet search | `GET /api/pets/search` | pet search |
| `pets.microchip` | no query | stored on the pet entity | pet API | pet forms |
| `pets.assigned_veterinarian_id` | none | none | serialized on the pet if present | no screen references it |
| `doctors.license_no` | no query | doctor CRUD; Rx uses `prescriptions.prescriber_license_no`, not this column | `/api/doctors` | `appointments.html` loads doctors for the vet list |
| `users.email` | `UserRepository.findByEmail` | login reset, user create | `/api/auth/password-reset/*`, `/api/users` | `login.html`, `manage-users.html` |
| `users.password`, `users.password_hash`, `users.role` | `findByUsername` | see section 8 | login and user admin | `login.html`, `manage-users.html` |

A btree index on `pets.name` does not help the current search, because the predicate is a contains-ignore-case match.

### Appointments and consultations

| Column | Queries | Services | API | Screens |
| --- | --- | --- | --- | --- |
| `appointments.pet_id` | `findByPetId`, `deleteByPetId` | booking, recycle bin | `/api/appointments` | `appointments.html`, `appointments-calendar.html`, `pet-records.html` |
| `appointments.date`, `vet`, `time` | `findByVet` (lower/trim, index-unfriendly), `findOverlappingAppointments` (`vet` + `date` + `time`, not cancelled, not deleted), `findByVetAndDateRange`, `findByDate` | `BayportService.validateVetAvailability` on create and update | `POST/PUT /api/appointments` | `appointments.html`, calendar |
| `appointments.code` | no query | stored on the entity | appointment JSON | appointment screens |
| `appointments.owner` | `findByOwner` (exact string) | `OwnerService.delete` scans all appointments in memory | appointment JSON | appointment screens |
| `consultations.pet_id` | `findByPetIdOrderByConsultDateDescIdDesc` | `ConsultationService` | `POST /api/consultations` | `consultations.html` |
| `consultations.appointment_id` | `countByAppointmentId` | consultation create | same | `consultations.html` links an appointment |

`countActiveAppointments` (any vet, same date and time) is defined and **never called**. The live rule is one appointment per vet per date+time string, excluding cancelled and soft-deleted rows. A unique index on `(date, time, vet)` would also reject a new booking after a cancel, and it would treat different spellings of the same vet as different people. That needs a decision before any database guard is added. The application check already exists.

V15 already created `idx_appointments_vet_date` on `(vet, date)`. That matches the overlap and date-range queries. It does not serve `findByDate`, which filters on `date` alone. A second index on `(date, vet)` is the one that would. Do not recreate `(vet, date)`.

### Procedures, prescriptions, billing, sales, reminders

| Column | Queries | Services | API | Screens |
| --- | --- | --- | --- | --- |
| `procedures.pet_id` | `findByPet_Id`, `deleteByPet_Id` | pet procedures | `/api/pets/{id}/procedures` | pet profile |
| `procedures.consultation_id` | `findByConsultationIdOrderByIdAsc` | consultation save | consultation API | `consultations.html` |
| `procedures.notes` | none by column | procedure save | procedure JSON | pet profile |
| `prescriptions.pet_id` | `findByPetId`, `countByPetId`, `deleteByPetId` | Rx and delete guards | `/api/prescriptions` | `prescriptions.html`, `rx-registry.js`, `consultations.html` |
| `billing_records.pet_id` | `findByPetId`, `countByPetId`; list/report use `findAll()` | `BillingService`, `ReportService` | `/api/billing` | `billing.html`, `dashboard.html`, `reports.html`, `pet-profile.html` |
| `billing_records.owner_id` | no repository method | copied from the pet | billing JSON | billing screens |
| `billing_records.consultation_id` | no repository method | set when a consultation creates an invoice | billing JSON | billing screens |
| `billing_records.status`, `issued_at` | filtered in memory after `findAll()` | billing list, reports | `GET /api/billing` | billing, dashboard, reports |
| `billing_records.amount`, `subtotal_amount`, `discount_amount` | none | `BillingRecord.refreshTotalFromLines`, `BillingService.create` sets `amount = subtotal - discount` | billing JSON | billing totals |
| `billing_lines.consultation_id`, `procedure_id` | `findByConsultationIdOrderByLineOrderAscIdAsc` | consultation invoice lines | billing JSON (`lines`) | billing detail |
| `billing_lines.inventory_item_id`, `quantity` | none | `PosService.savePending` | pending cart | `billing-checkout.js` |
| `sales.billing_id`, `sales.pet_id` | no method on those columns; queries filter `source` and `occurredAt` | `PosService`, `SalesService` | `/api/sales` | `pos.html`, `billing.html`, `reports.html` |
| `reminder.pet_id` | `findByPetId` | vaccine reminders | `/api/reminders`, `/api/reminders/pet/{petId}` | `reminders.html`, `pet-profile.html` |
| `reminder.owner_id` | no query | stored for email | reminder JSON | reminder screens |
| `reminder.date`, `sent` | `findBySentFalseAndDate`, `findBySentFalseAndDateAndType`, `findBySentFalseAndDateLessThanEqualAndType` | `ReminderScheduler` | dispatch-due | `reminders.html` |
| `pet_medical_records.pet_id` and the text columns | `findByPetIdOrderByRecordDateDescCreatedAtDesc` | `PetMedicalRecordService` | `/api/pets/{petId}/medical-records` | `assets/medical-history.js` |
| `notifications.user_id`, `is_read` | `findByUserIdAndReadFalse*`, `countByUserIdAndReadFalse` | `NotificationService` | `/api/notifications` | `assets/app-header.js` |
| `inventory_items.quantity` | no negative check in the database | `InventoryService` adjusts stock | `/api/inventory` | `inventory.html` |
| `audit_log.timestamp`, `entity_name`, `entity_id` | `findAll` sorted by `timestamp` | `AuditLogService` writes; controller pages and dumps | `/api/admin/audit-logs` | `activity-logs.html` |
| `data_access_log.timestamp`, `entity_name`, `entity_id` | `findAll` sorted by `timestamp` | `DataAccessLogService` | audit and data-access endpoints | `activity-logs.html` |
| `mfa_code.user_id`, `expires_at`, `code` | JPQL by user id, unused, and `expiresAt > now` | `MfaService` stores a BCrypt hash; legacy plaintext still verifies | login and user OTP | `login.html`, `manage-users.html` |

### Index plan, judged against those queries

Skip these. They already exist on a database that ran the matching migration. A baseline-only database is missing the notification indexes (see section 3), so the notification index should be created only with an existence check.

| Requested index | Verdict |
| --- | --- |
| `appointments (vet, date)` | Already `idx_appointments_vet_date` from V15. Skip. |
| `appointments (date, vet)` | Useful for `findByDate`. Not present. Safe to add later. |
| `appointments (pet_id)` | Useful for `findByPetId`. Not present. |
| `pets (owner_id)` | Already `idx_pets_owner` from V15. Skip. |
| `pets (name)` | Current search is `LIKE '%value%'`. Low value. |
| `pets (microchip)` | No query uses it. Only useful once uniqueness is enforced. |
| `billing_records (status, issued_at)` | Current code loads every invoice and filters in Java. The index will not be used until the query changes. |
| `billing_records (owner_id)` | No query filters on it. |
| `billing_records (pet_id)` | Already `idx_billing_pet` from V15. |
| `reminder (date, sent)` | Queries are `sent = false AND date …`. `(sent, date)` matches that predicate more closely. Either order is safe. Confirm with `EXPLAIN` before choosing. |
| `notifications (user_id, is_read)` | Matches the repository. Present only if V2 ran. Add with an existence check. |
| `audit_log (timestamp)` | Matches the sort on the activity page. |
| `audit_log (entity_name, entity_id)` | No query filters on these columns today. |
| `data_access_log (timestamp)` | Same as audit. |
| `data_access_log (entity_name, entity_id)` | No filter query today. |
| `mfa_code (user_id, expires_at)` | Matches the OTP lookup. InnoDB already indexes `user_id` because of the foreign key. A composite index is still a better fit. Skip a duplicate single-column index on `user_id`. |

`findByVet` wraps the column in `LOWER(TRIM(...))`, so no ordinary index on `vet` will serve that one query.

## 7. Existing indexes and unique keys

From the baseline: `uk_roles_name`, `uk_users_username`, `uk_inventory_sku`, `uk_login_lockouts_key`, `idx_auth_rate_bucket (bucket_key, event_epoch)`, plus the foreign-key indexes InnoDB creates for the keys in section 5.

From V15, when that migration has run: `idx_appointments_vet_date (vet, date)`, `idx_pets_owner (owner_id)`, `idx_billing_pet (pet_id)`, `idx_prescriptions_pet (pet_id)`.

Not unique today, despite later phase notes: `appointments.code`, `pets.microchip`, `doctors.license_no`, `users.email`. MySQL unique indexes allow many NULLs. Empty strings would still collide. No duplicate check has been run, because no database was queried.

## 8. Security facts found while mapping (no code change)

### Password and role

New and reset passwords are BCrypt-encoded and written to **both** `users.password` and `users.password_hash` (`AuthController`, `BayportService`, `DataInitializer`).

The two login readers do not use the same column first:

- `CustomUserDetails.getPassword` uses `password`, then `password_hash`.
- `BayportService` password check calls `getPasswordHash()`, and that getter returns `password_hash` when it is set, otherwise `password`.
- `AuthController` copies `password_hash` into `password` when `password` is null, before authentication continues.

`users.role` is the value the app checks (`BayportService`, `SecurityUtils`, `RecordAccessService`, `NotificationService`). `user_roles` is filled from that string by `syncSecurityRoles`. Removing either column now would break login or authorization.

`MfaCode.code` is stored with BCrypt. `MfaService` still accepts a legacy plaintext match. Recovery codes are stored in `mfa_recovery_codes.code_hash` only. `users.totp_secret` is encrypted by `TotpSecretCipher` before save, and `TotpSecretMigration` rewrites leftover plaintext on startup. The encryption key is `bayport.security.totp-encryption-key`.

No mass password rewrite is proposed in this phase.

### SQL construction

JPA queries are parameterized. These statements concatenate a value into SQL. They are not request-parameter JPQL, and they are not changed here:

- `ClinicDatabaseBaseline.tableExists` concatenates a table name. Callers pass fixed names (`users`, `flyway_schema_history`).
- `ClinicBackupService` and `DesktopDatabaseBackup` concatenate a file path into H2 `BACKUP TO`.
- `H2PasswordBootstrap` concatenates a password into `ALTER USER`.

### Scheduled cleanup

`AuthRateEventRepository` can delete events older than a cutoff for one bucket key. There is no scheduled job that purges `auth_rate_events`, expired `mfa_code`, or stale `login_lockouts`. `ReminderScheduler` and `ClinicBackupService` already use `@Scheduled` for other work. The newest commit did not add that cleanup.

### Least privilege

Not applied. The app user is expected to run Flyway (`ALTER`, `CREATE`) on startup today. `AuditLogController` deletes audit rows, so a production user with no `DELETE` on `audit_log` would break that admin action. That change needs a product decision.

## 9. Verification

Command run from `bayport-backend`, with `JAVA_HOME` pointed at the JDK already on this machine (`.tools/jdk`, Java 17): `mvnw.cmd -q test`.

27 test classes, 72 tests, 0 failures, 0 errors, 0 skipped. The suite does not boot the app and does not apply Flyway, so this does not prove `ddl-auto=validate` against MySQL.

## 10. What this phase did not do

- Did not edit V1–V17.
- Did not add V18.
- Did not change `ddl-auto`.
- Did not run the app against MySQL, and did not run `mysqldump`.
- Did not inspect a live database, so there are no orphan counts, duplicate counts, negative quantities, or non-BCrypt password counts.
- Did not add tests.

## 11. Decisions needed before Phase 1

1. Confirm `ddl-auto` stays as it is for this phase. Say so if `h2` or `desktop` should move to `validate` later. That move is not safe until the three missing billing columns are in the SQL.
2. Approve or reject a future V18 that only adds `billing_records.created_by`, `billing_lines.inventory_item_id`, and `billing_lines.quantity`. Without it, `production` plus `validate` cannot boot.
3. Phase 1’s “apply V1 through V13 on a clean MySQL database” conflicts with the baseline design. Confirm the boot check should be: empty database, baseline script, Flyway baseline 13, migrate V14–V17, plus the approved V18, then start with `validate`.
4. Confirm `pets.assigned_veterinarian_id` is `users.id`, unused, and must not get a `doctors` foreign key.
5. The vet double-book rule already lives in `BayportService.validateVetAvailability`. A unique index is a separate decision because of cancelled rows and free-text vet names.
6. This audit is on `db-hardening`, cut from `dfe78a1`. `main` is still `32156d5`.

## 12. Smoke check

No behavior changed. A manual pass is only to confirm the running app is the same one QA already has:

1. Log in with MFA.
2. Add an owner and a pet.
3. Book an appointment.
4. Open a consultation and save a prescription.
5. Create a pending invoice and take a payment.
6. Adjust an inventory item.
7. Open reminders and the notification bell.
8. Open backups and confirm the page still lists the latest run. The newest commit changed restore so an H2 restore waits for a restart.

Affected screens if a later phase adds the three billing columns or a new error: `billing.html`, `assets/billing-checkout.js`, `dashboard.html`, `reports.html`, `pet-profile.html`, `pos.html`. No response field is added or removed in this phase.
