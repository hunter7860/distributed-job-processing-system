package com.jobprocessor.service;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(
        name = "job.scheduling.enabled",
        havingValue = "true",
        matchIfMissing = true
)
public class JobRecoveryScheduler {

    private final JobRecoveryService jobRecoveryService;

    public JobRecoveryScheduler(JobRecoveryService jobRecoveryService) {
        this.jobRecoveryService = jobRecoveryService;
    }

    @Scheduled(fixedDelayString = "${job.recovery.interval-ms:10000}")
    public void recoverStaleJobs() {
        jobRecoveryService.recoverStaleJobs();
    }
}