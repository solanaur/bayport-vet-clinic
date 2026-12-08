package com.bayport.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SmsControlStoreTest {

    @TempDir
    Path tempDir;

    @Test
    void pauseSurvivesReload() {
        Path file = tempDir.resolve("sms-control.json");
        SmsControlStore first = new SmsControlStore(file.toString(), new ObjectMapper());
        assertTrue(first.isOutboundEnabled());
        first.setOutboundEnabled(false);
        assertFalse(first.isOutboundEnabled());

        SmsControlStore second = new SmsControlStore(file.toString(), new ObjectMapper());
        assertFalse(second.isOutboundEnabled());
        second.setOutboundEnabled(true);
        assertTrue(second.isOutboundEnabled());
    }
}
