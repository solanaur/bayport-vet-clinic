package com.bayport.security;

import java.time.LocalDateTime;

/**
 * Cutoffs for expired login artifacts. Active codes, open rate windows, and
 * unfinished failure counts stay.
 */
public final class AuthCleanupRules {

    /** Extra hour beyond the rate-limit window so a request still being counted is kept. */
    public static final long RATE_GRACE_SECONDS = 3600L;

    /** Expired MFA codes and finished locks are kept for an hour before removal. */
    public static final long LOCK_GRACE_SECONDS = 3600L;

    private AuthCleanupRules() {}

    public static long rateEventCutoffEpoch(long nowEpoch, long windowSeconds) {
        long window = Math.max(60L, windowSeconds);
        return nowEpoch - window - RATE_GRACE_SECONDS;
    }

    public static boolean rateEventExpired(long eventEpoch, long nowEpoch, long windowSeconds) {
        return eventEpoch < rateEventCutoffEpoch(nowEpoch, windowSeconds);
    }

    public static LocalDateTime mfaCutoff(LocalDateTime now) {
        return now.minusSeconds(LOCK_GRACE_SECONDS);
    }

    public static boolean mfaExpired(LocalDateTime expiresAt, LocalDateTime now) {
        return expiresAt != null && expiresAt.isBefore(mfaCutoff(now));
    }

    /**
     * A lockout row still holds the failure count until a real lock has ended.
     * Backoff rows ({@code lockedUntilEpoch == 0}) are not stale.
     */
    public static long lockoutCutoffEpoch(long nowEpoch) {
        return nowEpoch - LOCK_GRACE_SECONDS;
    }

    public static boolean lockoutStale(long lockedUntilEpoch, long nextAllowedEpoch, long nowEpoch) {
        long cutoff = lockoutCutoffEpoch(nowEpoch);
        return lockedUntilEpoch > 0 && lockedUntilEpoch < cutoff && nextAllowedEpoch < cutoff;
    }
}
