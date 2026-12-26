
package com.jobprocessor.service;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.jobprocessor.entity.Job;
import com.jobprocessor.entity.JobStatus;
import com.jobprocessor.entity.OutboxEvent;
import com.jobprocessor.repository.JobRepository;
import com.jobprocessor.repository.OutboxRepository;


@Service
public class JobRecoveryService {

    private static final int MAX_RETRIES = 3;
    private static final int BATCH_SIZE = 10;

    @Value("${job.recovery.timeout-seconds:60}")
    private long timeoutSeconds;

    private final JobRepository jobRepository;
    private final OutboxRepository outboxRepository;

    public JobRecoveryService(
            JobRepository jobRepository,
            OutboxRepository outboxRepository) {
        this.jobRepository = jobRepository;
        this.outboxRepository = outboxRepository;
    }

    
    @Transactional
    public void recoverStaleJobs() {

        LocalDateTime cutoffTime =
                LocalDateTime.now().minusSeconds(timeoutSeconds);

        List<Job> staleJobs =
                jobRepository.findStaleJobs(cutoffTime, BATCH_SIZE);

        for (Job job : staleJobs) {

            int retryCount =
                    (job.getRetryCount() == null ? 0 : job.getRetryCount()) + 1;
                
            job.setExecutionToken(
            (job.getExecutionToken() == null ? 0L : job.getExecutionToken()) + 1
        );             
            job.setRetryCount(retryCount);
            job.setProcessingStartedAt(null);

            if (retryCount < MAX_RETRIES) {

                job.setStatus(JobStatus.PENDING);
                job.setErrorMessage(
                        "Worker timed out. Scheduling recovery attempt."
                );

                outboxRepository.save(
                        new OutboxEvent(job.getId(), "JOB_RECOVERED")
                );

                System.out.println(
                        "Recovered job: " + job.getId()
                                + ", retry count: " + retryCount
                );

            } else {

                job.setStatus(JobStatus.FAILED);
                job.setErrorMessage(
                        "Worker timed out. Maximum retry attempts reached."
                );

                outboxRepository.save(
                        new OutboxEvent(job.getId(), "JOB_FAILED")
                );

                System.out.println(
                        "Job permanently failed after recovery attempts: "
                                + job.getId()
                );
            }

            jobRepository.save(job);
        }

        if (!staleJobs.isEmpty()) {
            System.out.println(
                    "Crash recovery processed " + staleJobs.size() + " jobs."
            );
        }
    }
}
