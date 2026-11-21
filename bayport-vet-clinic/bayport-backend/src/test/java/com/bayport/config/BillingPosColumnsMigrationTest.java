package com.bayport.config;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BillingPosColumnsMigrationTest {

    @Test
    void v18AddsOnlyTheThreeBillingColumnsTheAppAlreadyWrites() throws Exception {
        String sql = stripComments(read("db/migration/V18__billing_pos_columns.sql")).toLowerCase(Locale.ROOT);
        assertTrue(sql.contains("billing_records"));
        assertTrue(sql.contains("created_by varchar(120) null"));
        assertTrue(sql.contains("billing_lines"));
        assertTrue(sql.contains("inventory_item_id bigint null"));
        assertTrue(sql.contains("quantity int null"));
        assertFalse(sql.contains("drop "));
        assertFalse(sql.contains("delete "));
        assertFalse(sql.contains("foreign key"));
        assertFalse(sql.contains("not null"));
    }

    @Test
    void rollbackDropsOnlyThoseThreeColumns() throws Exception {
        String sql = stripComments(read("db/rollback/V18__billing_pos_columns_rollback.sql")).toLowerCase(Locale.ROOT);
        assertTrue(sql.contains("drop column quantity"));
        assertTrue(sql.contains("drop column inventory_item_id"));
        assertTrue(sql.contains("drop column created_by"));
        assertFalse(sql.contains("drop table"));
        assertFalse(sql.contains("delete "));
        assertFalse(sql.contains("truncate"));
    }

    @Test
    void baselineInvoiceTablesDoNotAlreadyDeclareThoseColumns() throws Exception {
        String sql = read("db/baseline/mysql-clinic-schema.sql").toLowerCase();
        int records = sql.indexOf("create table if not exists billing_records");
        int lines = sql.indexOf("create table if not exists billing_lines");
        int sales = sql.indexOf("create table if not exists sales");
        assertTrue(records >= 0 && lines > records && sales > lines);
        String billingRecords = sql.substring(records, lines);
        String billingLines = sql.substring(lines, sales);
        assertFalse(billingRecords.contains("created_by"));
        assertFalse(billingLines.contains("inventory_item_id"));
        assertFalse(billingLines.contains("quantity"));
    }

    private static String read(String path) throws Exception {
        return new String(
                BillingPosColumnsMigrationTest.class.getClassLoader().getResourceAsStream(path).readAllBytes(),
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
