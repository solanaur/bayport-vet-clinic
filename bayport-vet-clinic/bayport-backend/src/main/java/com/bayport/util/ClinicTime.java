package com.bayport.util;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;

/**
 * Clinic-local clock for reminder scheduling and date-only comparisons.
 * Bayport operates on Asia/Manila independently of the JVM default zone.
 */
public final class ClinicTime {

    public static final String ZONE_ID = "Asia/Manila";
    public static final ZoneId ZONE = ZoneId.of(ZONE_ID);

    private ClinicTime() {
    }

    public static LocalDate today() {
        return LocalDate.now(ZONE);
    }

    public static LocalDateTime now() {
        return LocalDateTime.now(ZONE);
    }
}
