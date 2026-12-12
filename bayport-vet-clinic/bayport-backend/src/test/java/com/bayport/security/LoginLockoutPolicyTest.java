package com.bayport.security;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LoginLockoutPolicyTest {

    @Test
    void lockoutIsSeparatePerAddress() {
        assertNotEquals(LoginLockoutPolicy.key("admin", "10.0.0.8"), LoginLockoutPolicy.key("admin", "203.0.113.9"));
        assertEquals(LoginLockoutPolicy.key("Admin", "10.0.0.8"), LoginLockoutPolicy.key("admin", "10.0.0.8"));
    }

    @Test
    void thirdFailureLocksForFifteenMinutes() {
        LoginLockoutPolicy.Decision first = LoginLockoutPolicy.onFailure(0, 0, 1_000, 3, 900);
        assertEquals(1, first.failureCount());
        assertEquals(0, first.lockedUntilEpoch());
        assertFalse(LoginLockoutPolicy.blocked(first.lockedUntilEpoch(), first.nextAllowedEpoch(), 1_000));

        LoginLockoutPolicy.Decision second = LoginLockoutPolicy.onFailure(1, 0, 1_010, 3, 900);
        assertEquals(2, second.failureCount());
        assertEquals(0, second.lockedUntilEpoch());
        assertFalse(LoginLockoutPolicy.blocked(second.lockedUntilEpoch(), second.nextAllowedEpoch(), 1_010));

        LoginLockoutPolicy.Decision locked = LoginLockoutPolicy.onFailure(2, 0, 2_000, 3, 900);
        assertEquals(3, locked.failureCount());
        assertEquals(2_900, locked.lockedUntilEpoch());
        assertTrue(LoginLockoutPolicy.blocked(locked.lockedUntilEpoch(), locked.nextAllowedEpoch(), 2_000));
        assertTrue(LoginLockoutPolicy.blocked(locked.lockedUntilEpoch(), locked.nextAllowedEpoch(), 2_899));
        assertFalse(LoginLockoutPolicy.blocked(locked.lockedUntilEpoch(), locked.nextAllowedEpoch(), 2_900));
        assertEquals(900, LoginLockoutPolicy.secondsRemaining(locked.lockedUntilEpoch(), locked.nextAllowedEpoch(), 2_000));
    }

    @Test
    void furtherFailuresDuringLockDoNotShortenTheWindow() {
        LoginLockoutPolicy.Decision stillLocked = LoginLockoutPolicy.onFailure(3, 2_900, 2_100, 3, 900);
        assertEquals(2_900, stillLocked.lockedUntilEpoch());
        assertTrue(LoginLockoutPolicy.blocked(stillLocked.lockedUntilEpoch(), stillLocked.nextAllowedEpoch(), 2_100));
    }
}
