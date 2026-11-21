-- Undo V19 indexes only. Skips a name that is already absent.
-- Does not drop idx_notifications_user_is_read, which V2 may have created.
-- Does not drop tables or columns.

SET @db := DATABASE();

SET @sql := IF((SELECT COUNT(*) FROM information_schema.statistics WHERE table_schema=@db AND table_name='appointments' AND index_name='idx_appointments_date_vet')=0,'SELECT 1','DROP INDEX idx_appointments_date_vet ON appointments');
PREPARE _bp_stmt FROM @sql; EXECUTE _bp_stmt; DEALLOCATE PREPARE _bp_stmt;

SET @sql := IF((SELECT COUNT(*) FROM information_schema.statistics WHERE table_schema=@db AND table_name='appointments' AND index_name='idx_appointments_pet')=0,'SELECT 1','DROP INDEX idx_appointments_pet ON appointments');
PREPARE _bp_stmt FROM @sql; EXECUTE _bp_stmt; DEALLOCATE PREPARE _bp_stmt;

SET @sql := IF((SELECT COUNT(*) FROM information_schema.statistics WHERE table_schema=@db AND table_name='reminder' AND index_name='idx_reminder_sent_date')=0,'SELECT 1','DROP INDEX idx_reminder_sent_date ON reminder');
PREPARE _bp_stmt FROM @sql; EXECUTE _bp_stmt; DEALLOCATE PREPARE _bp_stmt;

SET @sql := IF((SELECT COUNT(*) FROM information_schema.statistics WHERE table_schema=@db AND table_name='notifications' AND index_name='idx_notifications_user_read')=0,'SELECT 1','DROP INDEX idx_notifications_user_read ON notifications');
PREPARE _bp_stmt FROM @sql; EXECUTE _bp_stmt; DEALLOCATE PREPARE _bp_stmt;

SET @sql := IF((SELECT COUNT(*) FROM information_schema.statistics WHERE table_schema=@db AND table_name='audit_log' AND index_name='idx_audit_log_timestamp')=0,'SELECT 1','DROP INDEX idx_audit_log_timestamp ON audit_log');
PREPARE _bp_stmt FROM @sql; EXECUTE _bp_stmt; DEALLOCATE PREPARE _bp_stmt;

SET @sql := IF((SELECT COUNT(*) FROM information_schema.statistics WHERE table_schema=@db AND table_name='data_access_log' AND index_name='idx_data_access_log_timestamp')=0,'SELECT 1','DROP INDEX idx_data_access_log_timestamp ON data_access_log');
PREPARE _bp_stmt FROM @sql; EXECUTE _bp_stmt; DEALLOCATE PREPARE _bp_stmt;

SET @sql := IF((SELECT COUNT(*) FROM information_schema.statistics WHERE table_schema=@db AND table_name='mfa_code' AND index_name='idx_mfa_code_user_expires')=0,'SELECT 1','DROP INDEX idx_mfa_code_user_expires ON mfa_code');
PREPARE _bp_stmt FROM @sql; EXECUTE _bp_stmt; DEALLOCATE PREPARE _bp_stmt;
