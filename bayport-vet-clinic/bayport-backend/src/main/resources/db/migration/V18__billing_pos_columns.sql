-- Columns the running app already writes on invoices and POS lines.
-- Nullable so existing rows stay valid. No foreign key and no backfill.
-- Safe to re-run when Hibernate already created the same columns.

SET @db := DATABASE();

SET @sql := IF((SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=@db AND table_name='billing_records' AND column_name='created_by')>0,'SELECT 1','ALTER TABLE billing_records ADD COLUMN created_by VARCHAR(120) NULL');
PREPARE _bp_stmt FROM @sql; EXECUTE _bp_stmt; DEALLOCATE PREPARE _bp_stmt;

SET @sql := IF((SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=@db AND table_name='billing_lines' AND column_name='inventory_item_id')>0,'SELECT 1','ALTER TABLE billing_lines ADD COLUMN inventory_item_id BIGINT NULL');
PREPARE _bp_stmt FROM @sql; EXECUTE _bp_stmt; DEALLOCATE PREPARE _bp_stmt;

SET @sql := IF((SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=@db AND table_name='billing_lines' AND column_name='quantity')>0,'SELECT 1','ALTER TABLE billing_lines ADD COLUMN quantity INT NULL');
PREPARE _bp_stmt FROM @sql; EXECUTE _bp_stmt; DEALLOCATE PREPARE _bp_stmt;
