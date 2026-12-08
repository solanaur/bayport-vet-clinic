package com.bayport.service;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EmailCloudConfigTest {

    @Test
    void cloudPreferResendIgnoresSmtpCredentialsForConfigured() {
        EmailService email = new EmailService(
                null, null, null, null,
                "clinic@example.com", "secret-password",
                true, "");

        assertTrue(email.isSmtpBlockedByCloudHost());
        assertFalse(email.isConfigured());
        assertFalse(email.canSendToAnyRecipient());
        assertEquals("none", email.describeProvider());

        Map<String, Object> status = email.connectivityStatus();
        assertEquals(false, status.get("configured"));
        assertEquals(true, status.get("smtpBlockedByCloudHost"));
        assertTrue(String.valueOf(status.get("detail")).toLowerCase().contains("smtp"));
    }

    @Test
    void withoutCredentialsReportsNotConfigured() {
        EmailService email = new EmailService(
                null, null, null, null,
                "", "",
                true, "");

        assertFalse(email.isConfigured());
        Map<String, Object> status = email.connectivityStatus();
        assertTrue(String.valueOf(status.get("detail")).toLowerCase().contains("not configured"));
    }

    @Test
    void desktopUsernameWithoutPasswordPointsAtMailEnv() {
        EmailService email = new EmailService(
                null, null, null, null,
                "bayportveterinaryclinic@gmail.com", "",
                false, "");

        assertFalse(email.isConfigured());
        Map<String, Object> status = email.connectivityStatus();
        assertEquals(false, status.get("configured"));
        assertTrue(String.valueOf(status.get("detail")).contains("SPRING_MAIL_PASSWORD"));
        assertTrue(String.valueOf(status.get("detail")).contains("data/mail.env"));
    }
}
