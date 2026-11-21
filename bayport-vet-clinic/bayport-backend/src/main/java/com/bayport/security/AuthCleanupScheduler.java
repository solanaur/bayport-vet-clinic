package com.bayport.security;

import com.bayport.repository.AuthRateEventRepository;
import com.bayport.repository.LoginLockoutRepository;
import com.bayport.repository.MfaCodeRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDateTime;

/**
 * Removes expired auth rows. Does not change passwords, recovery codes, or open login challenges.
 */
@Component
public class AuthCleanupScheduler {

    private static final Logger log = LoggerFactory.getLogger(AuthCleanupScheduler.class);

    private final AuthRateEventRepository rateEvents;
    private final MfaCodeRepository mfaCodes;
    private final LoginLockoutRepository lockouts;
    private final long windowSeconds;

    public AuthCleanupScheduler(
            AuthRateEventRepository rateEvents,
            MfaCodeRepository mfaCodes,
            LoginLockoutRepository lockouts,
            @Value("${bayport.security.rate-limit.window-seconds:900}") long windowSeconds) {
        this.rateEvents = rateEvents;
        this.mfaCodes = mfaCodes;
        this.lockouts = lockouts;
        this.windowSeconds = windowSeconds;
    }

    @Scheduled(cron = "${bayport.security.auth-cleanup-cron:0 15 3 * * *}")
    @Transactional
    public void purgeExpiredAuthRows() {
        long nowEpoch = Instant.now().getEpochSecond();
        LocalDateTime now = LocalDateTime.now();
        int rates = rateEvents.deleteOlderThan(AuthCleanupRules.rateEventCutoffEpoch(nowEpoch, windowSeconds));
        int codes = mfaCodes.deleteExpiredBefore(AuthCleanupRules.mfaCutoff(now));
        int locks = lockouts.deleteExpiredLocks(AuthCleanupRules.lockoutCutoffEpoch(nowEpoch));
        if (rates > 0 || codes > 0 || locks > 0) {
            log.info("Auth cleanup removed rateEvents={} mfaCodes={} lockouts={}", rates, codes, locks);
        }
    }
}
