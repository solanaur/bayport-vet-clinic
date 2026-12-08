package com.bayport.service;

import com.bayport.dto.ReminderDTO;
import com.bayport.entity.Reminder;
import com.bayport.entity.ReminderType;
import com.bayport.util.ClinicTime;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.ZoneId;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReminderStatusAndClinicTimeTest {

    @Test
    void clinicTime_usesAsiaManila() {
        assertEquals(ZoneId.of("Asia/Manila"), ClinicTime.ZONE);
        assertEquals(LocalDate.now(ClinicTime.ZONE), ClinicTime.today());
    }

    @Test
    void newReminder_staysPending_evenWhenNotificationDateIsTodayOrPast() {
        Reminder r = new Reminder();
        r.setType(ReminderType.PET);
        r.setDate(ClinicTime.today().minusDays(2));
        r.markPending();

        assertEquals("Pending", ReminderDTO.resolveStatus(r));
        assertFalse(r.isSent());
        assertFalse(r.isFailed());
        assertNull(r.getSentAt());
    }

    @Test
    void markSent_onlyAfterSuccessfulDeliverySemantics() {
        Reminder r = new Reminder();
        r.markPending();
        assertEquals("Pending", ReminderDTO.resolveStatus(r));

        r.markSent();
        assertEquals("Sent", ReminderDTO.resolveStatus(r));
        assertTrue(r.isSent());
        assertFalse(r.isFailed());
        assertNotNull(r.getSentAt());
    }

    @Test
    void markFailed_keepsUnsent_andSurfacesFailedStatus() {
        Reminder r = new Reminder();
        r.markPending();
        r.markFailed("SMTP rejected recipient");

        assertEquals("Failed", ReminderDTO.resolveStatus(r));
        assertFalse(r.isSent());
        assertTrue(r.isFailed());
        assertTrue(r.getLastError().contains("SMTP"));
        assertNull(r.getSentAt());
    }

    @Test
    void retryFromFailed_resetsToPendingThenCanSend() {
        Reminder r = new Reminder();
        r.markFailed("temporary");
        r.markPending();
        assertEquals("Pending", ReminderDTO.resolveStatus(r));

        r.markSent();
        assertEquals("Sent", ReminderDTO.resolveStatus(r));
    }

    @Test
    void futureNotificationDate_isStillPendingUntilDelivered() {
        Reminder r = new Reminder();
        r.setDate(ClinicTime.today().plusDays(5));
        r.markPending();
        assertEquals("Pending", ReminderDTO.resolveStatus(r));
        assertTrue(r.getDate().isAfter(ClinicTime.today()));
    }
}
