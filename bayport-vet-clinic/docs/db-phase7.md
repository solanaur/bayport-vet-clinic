# Phase 7 — design only

No code in this phase. Each item uses expand/contract: add a nullable column, backfill, write both places, switch reads, and drop the old column only in a later release after the screens have been verified.

## Name strings to ids

Today the screens store a name, not an id:

| Column | Replacement | Risk |
| --- | --- | --- |
| `appointments.owner`, `appointments.vet` | `owner_id`, `vet_user_id` | Vet names are free text. Two doctors with the same name, or a spelling change, would point at the wrong person. The double-book rule compares the name string. |
| `consultations.vet`, `procedures.vet` | `vet_user_id` | Same name risk. Consultation and procedure screens send the name. |
| `prescriptions.pet`, `prescriptions.owner`, `prescriptions.prescriber` | `pet_id` already exists. Add `owner_id` and `prescriber_user_id`. | `pet_id` is already the real link. The name columns are what the pad prints. |
| `pets.owner_name` | keep `owner_id`, which already exists | The pet form shows the name. Dropping `owner_name` changes the pet JSON. |

Backend: new nullable columns, dual-write in the existing services, read the id when it is set and the name otherwise. Frontend: `appointments.html`, `appointments-calendar.html`, `consultations.html`, `prescriptions.html`, `assets/rx-pad-editor.js`, `pet-records.html`, `pet-profile.html`. Do not remove the name fields from JSON until those files read the id.

Rollback: drop the new id columns. The name columns stay.

## Payments and billing totals

`billing_records.amount` is set in application code to `subtotal_amount - discount_amount`. Status is the string enum `PENDING`, `PAID`, `VOID`. There is no payments table, so a partial payment cannot be stored as its own row.

Proposed table `payments`: `id`, `billing_record_id`, `amount`, `paid_at`, `method`, `received_by`. Invoice status stays on `billing_records`. A check that `amount = subtotal_amount - discount_amount` waits until `orphans.sql` shows zero mismatches and zero incomplete totals.

Backend: `BillingService`, `PosService`, `BillingController`. Frontend: `billing.html`, `assets/billing-checkout.js`, `pos.html`, `reports.html`, `dashboard.html`.

Rollback: drop `payments`. Leave the invoice columns.

## Prescription and sale lines to inventory

`prescriptions` store the drug as text. `sale_lines.sku` is a string. Stock changes today go through `InventoryService` without a movement history table.

Proposed `stock_movements`: `id`, `inventory_item_id`, `quantity_delta`, `reason`, `billing_line_id`, `created_at`, `created_by`. Link a sale line to `inventory_item_id` the same way V18 did for `billing_lines`. Do not require every old text drug to match a medication row.

Backend: `PosService`, `InventoryService`. Frontend: `inventory.html`, `pos.html`, `billing.html`.

Rollback: drop the new table and the new nullable id. Existing stock quantities stay.

## Appointment time, weight, and age

`appointments.time`, `pets.weight`, and `prescriptions.days_supply` are loose types. `pets` also has `age`, `age_display`, and `date_of_birth`.

Changing a column type in place can reject rows that are not numbers. The safe path is a new nullable column (`time_of_day`, `weight_kg`) filled only when the old value parses, while the old column remains what the form reads.

Frontend: `appointments.html`, `pet-records.html`, `pet-profile.html`, `prescriptions.html`.

Rollback: drop the new columns.

## Still blocked

Foreign keys, unique indexes, and the appointment double-book index stay off until `db/checks/orphans.sql` is run on a copy of the clinic database and the blocking counts are zero.
