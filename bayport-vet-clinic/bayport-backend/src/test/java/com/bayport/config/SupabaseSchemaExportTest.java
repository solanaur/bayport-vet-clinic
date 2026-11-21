package com.bayport.config;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SupabaseSchemaExportTest {

    private static final Pattern MUTATION = Pattern.compile("\\b(drop|truncate|insert|update|delete)\\b");

    @Test
    void supabaseScriptCreatesTheEmptyClinicSchema() throws Exception {
        String raw = new String(
                getClass().getClassLoader().getResourceAsStream("db/supabase/schema.sql").readAllBytes(),
                StandardCharsets.UTF_8);
        String sql = stripComments(raw).toLowerCase(Locale.ROOT);

        assertEquals(31, count(sql, "create table public."));
        assertTrue(sql.contains("create table public.billing_records"));
        assertTrue(sql.contains("created_by varchar(120)"));
        assertTrue(sql.contains("inventory_item_id bigint"));
        assertTrue(sql.contains("quantity integer"));
        assertTrue(sql.contains("notes text"));
        assertTrue(sql.contains("description text"));
        assertTrue(sql.contains("treatment_plan text"));
        assertTrue(sql.contains("test_results text"));
        assertTrue(sql.contains("\"date\" date"));
        assertTrue(sql.contains("\"time\" varchar(255)"));
        assertTrue(sql.contains("\"timestamp\" timestamp(6)"));
        assertTrue(sql.contains("idx_appointments_date_vet"));
        assertTrue(sql.contains("idx_appointments_pet"));
        assertTrue(sql.contains("idx_reminder_sent_date"));
        assertTrue(sql.contains("idx_notifications_user_read"));
        assertTrue(sql.contains("idx_audit_log_timestamp"));
        assertTrue(sql.contains("idx_data_access_log_timestamp"));
        assertTrue(sql.contains("idx_mfa_code_user_expires"));
        assertTrue(sql.contains("enable row level security"));
        assertFalse(sql.contains("`"));
        assertFalse(sql.contains("modify column"));
        assertFalse(MUTATION.matcher(sql).find(), "schema script must only create objects");
    }

    private static int count(String sql, String token) {
        int found = 0;
        int from = 0;
        while (true) {
            int at = sql.indexOf(token, from);
            if (at < 0) {
                return found;
            }
            found++;
            from = at + token.length();
        }
    }

    private static String stripComments(String sql) {
        return sql.replaceAll("(?m)--.*$", "");
    }
}
