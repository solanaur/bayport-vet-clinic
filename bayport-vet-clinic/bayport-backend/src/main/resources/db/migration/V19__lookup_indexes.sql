-- Lookup indexes only. No column, constraint, or data change.
-- Each index is created only when that index name is absent.
-- Skipped indexes are recorded in docs/db-phase3.md.

SET @db := DATABASE();

SET @sql := IF((SELECT COUNT(*) FROM information_schema.statistics WHERE table_schema=@db AND table_name='appointments' AND index_name='idx_appointments_date_vet')>0,'SELECT 1','CREATE INDEX idx_appointments_date_vet ON appointments (`date`, vet)');
PREPARE _bp_stmt FROM @sql; EXECUTE _bp_stmt; DEALLOCATE PREPARE _bp_stmt;

SET @sql := IF((SELECT COUNT(*) FROM information_schema.statistics WHERE table_schema=@db AND table_name='appointments' AND index_name='idx_appointments_pet')>0,'SELECT 1','CREATE INDEX idx_appointments_pet ON appointments (pet_id)');
PREPARE _bp_stmt FROM @sql; EXECUTE _bp_stmt; DEALLOCATE PREPARE _bp_stmt;

SET @sql := IF((SELECT COUNT(*) FROM information_schema.statistics WHERE table_schema=@db AND table_name='reminder' AND index_name='idx_reminder_sent_date')>0,'SELECT 1','CREATE INDEX idx_reminder_sent_date ON reminder (sent, `date`)');
PREPARE _bp_stmt FROM @sql; EXECUTE _bp_stmt; DEALLOCATE PREPARE _bp_stmt;

SET @sql := IF((SELECT COUNT(*) FROM information_schema.statistics WHERE table_schema=@db AND table_name='notifications' AND index_name IN ('idx_notifications_user_is_read','idx_notifications_user_read'))>0,'SELECT 1','CREATE INDEX idx_notifications_user_read ON notifications (user_id, is_read)');
PREPARE _bp_stmt FROM @sql; EXECUTE _bp_stmt; DEALLOCATE PREPARE _bp_stmt;

SET @sql := IF((SELECT COUNT(*) FROM information_schema.statistics WHERE table_schema=@db AND table_name='audit_log' AND index_name='idx_audit_log_timestamp')>0,'SELECT 1','CREATE INDEX idx_audit_log_timestamp ON audit_log (`timestamp`)');
PREPARE _bp_stmt FROM @sql; EXECUTE _bp_stmt; DEALLOCATE PREPARE _bp_stmt;

SET @sql := IF((SELECT COUNT(*) FROM information_schema.statistics WHERE table_schema=@db AND table_name='data_access_log' AND index_name='idx_data_access_log_timestamp')>0,'SELECT 1','CREATE INDEX idx_data_access_log_timestamp ON data_access_log (`timestamp`)');
PREPARE _bp_stmt FROM @sql; EXECUTE _bp_stmt; DEALLOCATE PREPARE _bp_stmt;

SET @sql := IF((SELECT COUNT(*) FROM information_schema.statistics WHERE table_schema=@db AND table_name='mfa_code' AND index_name='idx_mfa_code_user_expires')>0,'SELECT 1','CREATE INDEX idx_mfa_code_user_expires ON mfa_code (user_id, expires_at)');
PREPARE _bp_stmt FROM @sql; EXECUTE _bp_stmt; DEALLOCATE PREPARE _bp_stmt;
