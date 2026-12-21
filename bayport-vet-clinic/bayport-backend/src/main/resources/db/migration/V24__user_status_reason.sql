-- Latest account deactivation / reactivation reason and metadata on users.
-- Nullable so existing rows stay valid. Safe to re-run when Hibernate already created the columns.

SET @db := DATABASE();

SET @sql := IF((SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=@db AND table_name='users' AND column_name='status_reason')>0,'SELECT 1','ALTER TABLE users ADD COLUMN status_reason VARCHAR(500) NULL');
PREPARE _bp_stmt FROM @sql; EXECUTE _bp_stmt; DEALLOCATE PREPARE _bp_stmt;

SET @sql := IF((SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=@db AND table_name='users' AND column_name='status_changed_at')>0,'SELECT 1','ALTER TABLE users ADD COLUMN status_changed_at DATETIME(6) NULL');
PREPARE _bp_stmt FROM @sql; EXECUTE _bp_stmt; DEALLOCATE PREPARE _bp_stmt;

SET @sql := IF((SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=@db AND table_name='users' AND column_name='status_changed_by')>0,'SELECT 1','ALTER TABLE users ADD COLUMN status_changed_by VARCHAR(100) NULL');
PREPARE _bp_stmt FROM @sql; EXECUTE _bp_stmt; DEALLOCATE PREPARE _bp_stmt;
