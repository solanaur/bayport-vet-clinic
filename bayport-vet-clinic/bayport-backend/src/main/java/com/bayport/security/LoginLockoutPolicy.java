package com.bayport.security;

/**
 * Lockout state for one username + IP pair. A failure from another address does not lock this pair.
 * After {@code maxFailures} wrong passwords, the pair is locked for {@code lockSeconds}.
 * While locked, even a correct password cannot sign in.
 */
public final class LoginLockoutPolicy {

    public record Decision(int failureCount, long lockedUntilEpoch, long nextAllowedEpoch) {}

    private LoginLockoutPolicy() {}

    public static String key(String username, String ip) {
        String name = username == null ? "" : username.trim().toLowerCase();
        String address = (ip == null || ip.isBlank()) ? "unknown" : ip.trim();
        return name + "|" + address;
    }

    public static Decision onFailure(int failureCount, long lockedUntilEpoch, long nowEpoch, int maxFailures, long lockSeconds) {
        int current = failureCount;
        // Lock window finished — start a fresh failure count.
        if (lockedUntilEpoch > 0 && nowEpoch >= lockedUntilEpoch) {
            current = 0;
        }
        // Still locked — keep the same lock end; do not shorten it.
        if (lockedUntilEpoch > nowEpoch) {
            return new Decision(Math.max(current, maxFailures), lockedUntilEpoch, lockedUntilEpoch);
        }

        int next = current + 1;
        int limit = Math.max(3, maxFailures);
        if (next >= limit) {
            long until = nowEpoch + Math.max(60, lockSeconds);
            return new Decision(next, until, until);
        }
        // Count the failure but do not apply a short cool-down — only the hard lock matters.
        return new Decision(next, 0L, 0L);
    }

    /** True only during the hard lock window (not short delays). */
    public static boolean blocked(long lockedUntilEpoch, long nextAllowedEpoch, long nowEpoch) {
        return lockedUntilEpoch > nowEpoch;
    }

    public static long secondsRemaining(long lockedUntilEpoch, long nextAllowedEpoch, long nowEpoch) {
        if (lockedUntilEpoch <= nowEpoch) {
            return 0L;
        }
        return lockedUntilEpoch - nowEpoch;
    }
}
