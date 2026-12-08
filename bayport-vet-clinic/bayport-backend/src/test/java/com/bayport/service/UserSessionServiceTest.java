package com.bayport.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UserSessionServiceTest {

    @Test
    void describeDeviceReadsBrowserAndOs() {
        assertEquals("Mac · Chrome",
                UserSessionService.describeDevice(
                        "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 Chrome/120.0.0.0 Safari/537.36",
                        null));
        assertEquals("Bayport Desktop",
                UserSessionService.describeDevice("Mozilla/5.0", "desktop"));
        assertTrue(UserSessionService.describeDevice("Mozilla/5.0 (Windows NT 10.0) Firefox/121.0", null)
                .contains("Firefox"));
        assertEquals("Mac · Chrome · A1B2",
                UserSessionService.describeDevice(
                        "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 Chrome/120.0.0.0 Safari/537.36",
                        null,
                        "dev_xxa1b2"));
    }
}
