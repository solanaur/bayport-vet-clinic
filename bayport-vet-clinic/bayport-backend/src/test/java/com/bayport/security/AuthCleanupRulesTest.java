package com.bayport.security;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AuthCleanupRulesTest {

    @Test
    void rateEventsInsideTheWindowAndGraceStay() {
        long now = 10_000;
        long window = 900;
        assertFalse(AuthCleanupRules.rateEventExpired(now - 100, now, window));
        assertFalse(AuthCleanupRules.rateEventExpired(now - window, now, window));
        assertFalse(AuthCleanupRules.rateEventExpired(now - window - AuthCleanupRules.RATE_GRACE_SECONDS, now, window));
        assertTrue(AuthCleanupRules.rateEventExpired(now - window - AuthCleanupRules.RATE_GRACE_SECONDS - 1, now, window));
    }

    @Test
    void unexpiredMfaCodesStay() {
        LocalDateTime now = LocalDateTime.of(2026, 11, 21, 8, 0);
        assertFalse(AuthCleanupRules.mfaExpired(now.plusMinutes(5), now));
        assertFalse(AuthCleanupRules.mfaExpired(now.minusMinutes(30), now));
        assertFalse(AuthCleanupRules.mfaExpired(null, now));
        assertTrue(AuthCleanupRules.mfaExpired(now.minusHours(2), now));
    }

    @Test
    void onlyFinishedLocksAreStale() {
        long now = 20_000;
        assertFalse(AuthCleanupRules.lockoutStale(0, now - 10_000, now));
        assertFalse(AuthCleanupRules.lockoutStale(now + 60, now + 60, now));
        assertFalse(AuthCleanupRules.lockoutStale(now - 10, now - 10, now));
        assertTrue(AuthCleanupRules.lockoutStale(now - AuthCleanupRules.LOCK_GRACE_SECONDS - 5,
                now - AuthCleanupRules.LOCK_GRACE_SECONDS - 5, now));
    }
}
