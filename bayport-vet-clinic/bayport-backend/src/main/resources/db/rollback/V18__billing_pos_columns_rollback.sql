-- Undo V18 only. Do not run this after the clinic has saved invoices that use these columns.
-- Drops the three columns V18 adds. Does not drop tables or other columns.

ALTER TABLE billing_lines DROP COLUMN quantity;
ALTER TABLE billing_lines DROP COLUMN inventory_item_id;
ALTER TABLE billing_records DROP COLUMN created_by;
