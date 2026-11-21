package com.bayport.config;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OrphanCheckScriptTest {

    @Test
    void orphanScriptOnlySelectsAndCoversTheRequestedChecks() throws Exception {
        String raw = new String(
                getClass().getClassLoader().getResourceAsStream("db/checks/orphans.sql").readAllBytes(),
                StandardCharsets.UTF_8);
        String sql = stripComments(raw).toLowerCase(Locale.ROOT);
        assertTrue(sql.contains("select"));
        assertTrue(sql.contains("pets.owner_id missing owner"));
        assertTrue(sql.contains("pets.assigned_veterinarian_id missing user"));
        assertTrue(sql.contains("pets.assigned_veterinarian_id not in doctors (informational)"));
        assertTrue(sql.contains("appointments.pet_id missing pet"));
        assertTrue(sql.contains("consultations.pet_id missing pet"));
        assertTrue(sql.contains("consultations.appointment_id missing appointment"));
        assertTrue(sql.contains("procedures.pet_id missing pet"));
        assertTrue(sql.contains("procedures.consultation_id missing consultation"));
        assertTrue(sql.contains("prescriptions.pet_id missing pet"));
        assertTrue(sql.contains("billing_records.pet_id missing pet"));
        assertTrue(sql.contains("billing_records.owner_id missing owner"));
        assertTrue(sql.contains("billing_records.consultation_id missing consultation"));
        assertTrue(sql.contains("billing_lines.consultation_id missing consultation"));
        assertTrue(sql.contains("billing_lines.procedure_id missing procedure"));
        assertTrue(sql.contains("sales.billing_id missing billing_record"));
        assertTrue(sql.contains("sales.pet_id missing pet"));
        assertTrue(sql.contains("reminder.pet_id missing pet"));
        assertTrue(sql.contains("reminder.owner_id missing owner"));
        assertTrue(sql.contains("pet_medical_records.pet_id missing pet"));
        assertTrue(sql.contains("notifications.user_id missing user"));
        assertTrue(sql.contains("duplicate appointments.code groups"));
        assertTrue(sql.contains("duplicate pets.microchip groups"));
        assertTrue(sql.contains("duplicate doctors.license_no groups"));
        assertTrue(sql.contains("duplicate users.email groups"));
        assertTrue(sql.contains("double-booked vet slots"));
        assertTrue(sql.contains("inventory_items.quantity negative"));
        assertTrue(sql.contains("users.password not bcrypt"));
        assertTrue(sql.contains("users.password_hash not bcrypt"));
        assertTrue(sql.contains("billing amount mismatch"));
        assertFalse(sql.contains("insert "));
        assertFalse(sql.contains("update "));
        assertFalse(sql.contains("delete "));
        assertFalse(sql.contains("drop "));
        assertFalse(sql.contains("alter "));
        assertFalse(sql.contains("truncate"));
    }

    private static String stripComments(String sql) {
        StringBuilder out = new StringBuilder();
        for (String line : sql.split("\\R")) {
            String trimmed = line.trim();
            if (trimmed.startsWith("--")) {
                continue;
            }
            out.append(line).append('\n');
        }
        return out.toString();
    }
}
