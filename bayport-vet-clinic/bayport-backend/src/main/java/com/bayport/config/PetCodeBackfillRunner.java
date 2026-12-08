package com.bayport.config;

import com.bayport.service.PetCodeService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * One-time (idempotent) assignment of Unique Pet IDs to legacy pet rows.
 */
@Component
@Order(20)
public class PetCodeBackfillRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(PetCodeBackfillRunner.class);

    private final PetCodeService petCodeService;

    public PetCodeBackfillRunner(PetCodeService petCodeService) {
        this.petCodeService = petCodeService;
    }

    @Override
    public void run(ApplicationArguments args) {
        try {
            int assigned = petCodeService.backfillMissingCodes();
            if (assigned > 0) {
                log.info("Pet ID backfill complete: {} pets updated", assigned);
            }
        } catch (Exception e) {
            log.warn("Pet ID backfill skipped: {}", e.getMessage());
        }
    }
}
