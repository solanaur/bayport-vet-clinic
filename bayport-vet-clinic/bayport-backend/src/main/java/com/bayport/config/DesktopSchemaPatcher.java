package com.bayport.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.Statement;

/**
 * Existing H2 files can predate newer NOT NULL columns. Hibernate's ddl-auto=update
 * cannot add those columns when rows already exist, which then breaks notifications
 * and appointment create. Patch them with defaults at startup.
 */
@Component
@Order(1)
public class DesktopSchemaPatcher implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DesktopSchemaPatcher.class);

    private final DataSource dataSource;

    public DesktopSchemaPatcher(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public void run(ApplicationArguments args) {
        try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement()) {
            execQuiet(statement, "ALTER TABLE notifications ADD COLUMN IF NOT EXISTS is_read BOOLEAN DEFAULT FALSE");
            execQuiet(statement, "UPDATE notifications SET is_read = FALSE WHERE is_read IS NULL");
            patchLegacyReadColumn(connection, statement);
            execQuiet(statement, "ALTER TABLE mfa_code ADD COLUMN IF NOT EXISTS attempt_count INT DEFAULT 0");
            execQuiet(statement, "UPDATE mfa_code SET attempt_count = 0 WHERE attempt_count IS NULL");
            execQuiet(statement, "ALTER TABLE print_jobs ADD COLUMN IF NOT EXISTS attempt_count INT DEFAULT 0");
            execQuiet(statement, "UPDATE print_jobs SET attempt_count = 0 WHERE attempt_count IS NULL");
            execQuiet(statement, "ALTER TABLE users ADD COLUMN IF NOT EXISTS totp_secret VARCHAR(512)");
            execQuiet(statement, "ALTER TABLE users ALTER COLUMN totp_secret VARCHAR(512)");
            execQuiet(statement, "ALTER TABLE users ALTER COLUMN totp_secret TYPE VARCHAR(512)");
            execQuiet(statement, "ALTER TABLE users MODIFY COLUMN totp_secret VARCHAR(512) NULL");
            boolean addPrompted = !hasColumn(connection, "USERS", "TOTP_PROMPTED");
            boolean addConfirmed = !hasColumn(connection, "USERS", "TOTP_CONFIRMED");
            execQuiet(statement, "ALTER TABLE users ADD COLUMN IF NOT EXISTS totp_prompted BOOLEAN DEFAULT FALSE");
            execQuiet(statement, "ALTER TABLE users ADD COLUMN IF NOT EXISTS totp_confirmed BOOLEAN DEFAULT FALSE");
            execQuiet(statement, "ALTER TABLE users ADD COLUMN IF NOT EXISTS phone VARCHAR(32)");
            execQuiet(statement, "ALTER TABLE users ADD COLUMN IF NOT EXISTS must_change_password BOOLEAN DEFAULT FALSE");
            execQuiet(statement, "ALTER TABLE users ADD COLUMN IF NOT EXISTS totp_last_step BIGINT");
            execQuiet(statement, "ALTER TABLE users ADD COLUMN IF NOT EXISTS token_version INT DEFAULT 0");
            execQuiet(statement, "UPDATE users SET token_version = 0 WHERE token_version IS NULL");
            execQuiet(statement, "ALTER TABLE users DROP COLUMN IF EXISTS display_password");
            execQuiet(statement, "ALTER TABLE users DROP COLUMN display_password");
            if (addPrompted || addConfirmed) {
                execQuiet(statement, "UPDATE users SET totp_prompted = TRUE, totp_confirmed = TRUE "
                        + "WHERE totp_secret IS NOT NULL AND CHAR_LENGTH(totp_secret) > 0");
            }
            // Clinical notes on procedures often include diagnosis + findings and exceed VARCHAR(255).
            widenTextColumn(statement, "procedures", "notes");
            widenTextColumn(statement, "procedures", "medications");
            widenTextColumn(statement, "consultations", "notes");
            widenTextColumn(statement, "consultations", "diagnosis");
            execQuiet(statement, "ALTER TABLE reminder ADD COLUMN IF NOT EXISTS failed BOOLEAN DEFAULT FALSE");
            execQuiet(statement, "ALTER TABLE reminder ADD COLUMN IF NOT EXISTS title VARCHAR(255)");
            execQuiet(statement, "ALTER TABLE reminder ADD COLUMN IF NOT EXISTS last_error VARCHAR(500)");
            execQuiet(statement, "ALTER TABLE reminder ADD COLUMN IF NOT EXISTS service_date DATE");
            execQuiet(statement, "ALTER TABLE reminder ADD COLUMN IF NOT EXISTS consultation_id BIGINT");
            execQuiet(statement, "UPDATE reminder SET failed = FALSE WHERE failed IS NULL");
            execQuiet(statement, "UPDATE reminder SET service_date = date WHERE service_date IS NULL AND date IS NOT NULL");
            widenTextColumn(statement, "reminder", "message");
            execQuiet(statement, "ALTER TABLE consultations ADD COLUMN IF NOT EXISTS follow_up_date DATE");
            execQuiet(statement, "ALTER TABLE consultations ADD COLUMN IF NOT EXISTS follow_up_advance_days INT");
            execQuiet(statement, "CREATE INDEX IF NOT EXISTS idx_reminder_consultation_id ON reminder (consultation_id)");
            execQuiet(statement, "ALTER TABLE pets ADD COLUMN IF NOT EXISTS pet_code VARCHAR(32)");
            execQuiet(statement, "CREATE UNIQUE INDEX IF NOT EXISTS uk_pets_pet_code ON pets (pet_code)");
            execQuiet(statement, "CREATE TABLE IF NOT EXISTS pet_code_sequence (id INT PRIMARY KEY, next_value BIGINT NOT NULL)");
            execQuiet(statement, "INSERT INTO pet_code_sequence (id, next_value) SELECT 1, 1 WHERE NOT EXISTS (SELECT 1 FROM pet_code_sequence WHERE id = 1)");
            // Access & Devices — Hibernate ddl-auto usually creates this; keep an explicit H2 fallback.
            execQuiet(statement, "CREATE TABLE IF NOT EXISTS user_sessions ("
                    + "id BIGINT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY, "
                    + "session_key VARCHAR(64) NOT NULL, "
                    + "user_id BIGINT NOT NULL, "
                    + "device_label VARCHAR(160) NOT NULL, "
                    + "user_agent VARCHAR(512), "
                    + "ip_address VARCHAR(64), "
                    + "client_device_id VARCHAR(80), "
                    + "created_at TIMESTAMP NOT NULL, "
                    + "last_seen_at TIMESTAMP NOT NULL, "
                    + "revoked_at TIMESTAMP, "
                    + "revoke_reason VARCHAR(80)"
                    + ")");
            execQuiet(statement, "CREATE UNIQUE INDEX IF NOT EXISTS uk_user_sessions_key ON user_sessions (session_key)");
            execQuiet(statement, "CREATE INDEX IF NOT EXISTS idx_user_sessions_user_active ON user_sessions (user_id, revoked_at)");
            log.info("Desktop schema columns verified (is_read, READ, attempt_count, totp, phone, clinical text, reminder status, follow-up, pet_code, user_sessions)");
        } catch (Exception e) {
            log.warn("Desktop schema patch skipped: {}", e.getMessage());
        }
    }

    /** Widen legacy VARCHAR clinical fields to CLOB/TEXT across H2/MySQL dialects. */
    private static void widenTextColumn(Statement statement, String table, String column) {
        execQuiet(statement, "ALTER TABLE " + table + " ALTER COLUMN " + column + " SET DATA TYPE CLOB");
        execQuiet(statement, "ALTER TABLE " + table + " ALTER COLUMN " + column + " CLOB");
        execQuiet(statement, "ALTER TABLE " + table + " MODIFY COLUMN " + column + " TEXT NULL");
        execQuiet(statement, "ALTER TABLE " + table + " ALTER COLUMN " + column + " TYPE TEXT");
    }

    /**
     * Older H2 schemas kept a reserved {@code READ} column that is NOT NULL with no default.
     * Hibernate only writes {@code is_read}, so OTP admin-notification inserts fail.
     */
    private void patchLegacyReadColumn(Connection connection, Statement statement) {
        if (!hasColumn(connection, "NOTIFICATIONS", "READ")) {
            return;
        }
        execQuiet(statement, "UPDATE notifications SET \"READ\" = FALSE WHERE \"READ\" IS NULL");
        execQuiet(statement, "ALTER TABLE notifications ALTER COLUMN \"READ\" SET DEFAULT FALSE");
        execQuiet(statement, "ALTER TABLE notifications ALTER COLUMN \"READ\" SET NULL");
    }

    private static boolean hasColumn(Connection connection, String table, String column) {
        try {
            DatabaseMetaData meta = connection.getMetaData();
            if (columnExists(meta, table, column) || columnExists(meta, table.toLowerCase(), column.toLowerCase())) {
                return true;
            }
        } catch (Exception e) {
            log.debug("Could not inspect {}.{}: {}", table, column, e.getMessage());
        }
        return false;
    }

    private static boolean columnExists(DatabaseMetaData meta, String table, String column) throws Exception {
        try (ResultSet rs = meta.getColumns(null, null, table, column)) {
            return rs.next();
        }
    }

    private static void execQuiet(Statement statement, String sql) {
        try {
            statement.execute(sql);
        } catch (Exception e) {
            log.debug("Schema statement skipped: {} ({})", sql, e.getMessage());
        }
    }
}
