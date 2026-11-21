package com.bayport.config;

import com.bayport.entity.PetMedicalRecord;
import com.bayport.entity.Procedure;
import jakarta.persistence.Column;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClinicalTextMigrationTest {

    @Test
    void v20WidensOnlyTheClinicalTextColumns() throws Exception {
        String sql = stripComments(read("db/migration/V20__widen_clinical_text.sql")).toLowerCase(Locale.ROOT);
        assertTrue(sql.contains("alter table procedures modify column notes text null"));
        assertTrue(sql.contains("alter table pet_medical_records modify column description text null"));
        assertTrue(sql.contains("alter table pet_medical_records modify column diagnosis text null"));
        assertTrue(sql.contains("alter table pet_medical_records modify column treatment_plan text null"));
        assertTrue(sql.contains("alter table pet_medical_records modify column test_results text null"));
        assertFalse(sql.contains("drop "));
        assertFalse(sql.contains("not null"));
        assertFalse(sql.contains("varchar"));
    }

    @Test
    void rollbackRestoresVarcharWithoutDroppingRows() throws Exception {
        String sql = stripComments(read("db/rollback/V20__widen_clinical_text_rollback.sql")).toLowerCase(Locale.ROOT);
        assertTrue(sql.contains("modify column notes varchar(255) null"));
        assertTrue(sql.contains("modify column test_results varchar(255) null"));
        assertFalse(sql.contains("drop "));
        assertFalse(sql.contains("delete "));
    }

    @Test
    void entitiesMapThoseFieldsAsText() throws Exception {
        assertEquals("TEXT", columnDefinition(Procedure.class, "notes"));
        assertEquals("TEXT", columnDefinition(PetMedicalRecord.class, "description"));
        assertEquals("TEXT", columnDefinition(PetMedicalRecord.class, "diagnosis"));
        assertEquals("TEXT", columnDefinition(PetMedicalRecord.class, "treatmentPlan"));
        assertEquals("TEXT", columnDefinition(PetMedicalRecord.class, "testResults"));
    }

    private static String columnDefinition(Class<?> type, String fieldName) throws Exception {
        Field field = type.getDeclaredField(fieldName);
        Column column = field.getAnnotation(Column.class);
        assertTrue(column != null);
        return column.columnDefinition();
    }

    private static String read(String path) throws Exception {
        return new String(
                ClinicalTextMigrationTest.class.getClassLoader().getResourceAsStream(path).readAllBytes(),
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
