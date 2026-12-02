package com.bayport.config;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LookupIndexMigrationTest {

    @Test
    void v19AddsOnlyUsefulLookupIndexes() throws Exception {
        String sql = stripComments(read("db/migration/V19__lookup_indexes.sql")).toLowerCase(Locale.ROOT);
        assertTrue(sql.contains("idx_appointments_date_vet"));
        assertTrue(sql.contains("idx_appointments_pet"));
        assertTrue(sql.contains("idx_reminder_sent_date"));
        assertTrue(sql.contains("idx_notifications_user_read"));
        assertTrue(sql.contains("idx_notifications_user_is_read"));
        assertTrue(sql.contains("idx_audit_log_timestamp"));
        assertTrue(sql.contains("idx_data_access_log_timestamp"));
        assertTrue(sql.contains("idx_mfa_code_user_expires"));
        assertFalse(sql.contains("idx_appointments_vet_date"));
        assertFalse(sql.contains("idx_pets_owner"));
        assertFalse(sql.contains("add column"));
        assertFalse(sql.contains("drop "));
        assertFalse(sql.contains("unique"));
    }

    @Test
    void rollbackDropsOnlyV19IndexNames() throws Exception {
        String sql = stripComments(read("db/rollback/V19__lookup_indexes_rollback.sql")).toLowerCase(Locale.ROOT);
        assertTrue(sql.contains("drop index idx_appointments_date_vet"));
        assertTrue(sql.contains("drop index idx_notifications_user_read"));
        assertFalse(sql.contains("idx_notifications_user_is_read"));
        assertFalse(sql.contains("drop table"));
        assertFalse(sql.contains("drop column"));
    }

    private static String read(String path) throws Exception {
        return new String(
                LookupIndexMigrationTest.class.getClassLoader().getResourceAsStream(path).readAllBytes(),
                StandardCharsets.UTF_8);
    }

    private static String stripComments(String sql) {
        StringBuilder out = new StringBuilder();
        for (String line : sql.split("\\R")) {
            if (line.trim().startsWith("--")) {
                continue;
            }
            out.append(line).append('\n');
        }
        return out.toString();
    }
}
