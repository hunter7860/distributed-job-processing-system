
package com.jobprocessor.integration;

import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import com.jobprocessor.entity.Job;
import com.jobprocessor.entity.JobStatus;
import com.jobprocessor.entity.OutboxEvent;
import com.jobprocessor.repository.JobRepository;
import com.jobprocessor.repository.OutboxRepository;
import com.jobprocessor.service.JobCreationService;
import com.jobprocessor.service.JobRecoveryService;

@SpringBootTest(properties = {
        "spring.rabbitmq.listener.simple.auto-startup=false",
        "job.scheduling.enabled=false"
})
@Testcontainers
@Import(PostgresIntegrationTest.RollbackTestConfig.class)
class PostgresIntegrationTest {

    @Container
    static PostgreSQLContainer<?> postgres =
            new PostgreSQLContainer<>("postgres:17-alpine")
                    .withDatabaseName("job_processor_test")
                    .withUsername("test")
                    .withPassword("test");

    @DynamicPropertySource
    static void configureDatabase(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    @Autowired
    private JobRepository jobRepository;

    @Autowired
    private OutboxRepository outboxRepository;

    @Autowired
    private JobCreationService jobCreationService;

    @Autowired
    private RollbackTestService rollbackTestService;

    @Autowired
    private JobRecoveryService jobRecoveryService;

    @BeforeEach
    void cleanDatabase() {
        outboxRepository.deleteAll();
        jobRepository.deleteAll();
    }

    private Job createJob() {
        Job job = new Job();
        job.setTaskName("SEND_EMAIL");
        job.setPayload("{\"email\":\"test@example.com\"}");
        return job;
    }

    @Test
    void shouldPersistJobAndOutboxEvent() {

        JobCreationServiceResult result =
                createJobAndGetResult();

        Job savedJob = result.job();

        assertNotNull(savedJob.getId());
        assertEquals(JobStatus.PENDING, savedJob.getStatus());

        List<OutboxEvent> events = outboxRepository.findAll();

        assertEquals(1, events.size());
        assertEquals(savedJob.getId(), events.get(0).getJobId());
        assertEquals("JOB_CREATED", events.get(0).getEventType());
        assertNull(events.get(0).getPublishedAt());
    }

    private JobCreationServiceResult createJobAndGetResult() {
        var result = jobCreationService.createJob(createJob());
        return new JobCreationServiceResult(result.job());
    }

    record JobCreationServiceResult(Job job) {
    }

    @Test
    void shouldRollbackJobAndOutboxWhenTransactionFails() {

        assertThrows(
                IllegalStateException.class,
                () -> rollbackTestService.createJobAndFail(createJob())
        );

        assertEquals(0, jobRepository.count());
        assertEquals(0, outboxRepository.count());
    }

    @Test
    void shouldAllowOnlyOneWorkerToClaimJob() throws Exception {

        Job savedJob = jobRepository.save(createJob());

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        ExecutorService executor = Executors.newFixedThreadPool(2);

        try {
            Future<Integer> firstWorker = executor.submit(() -> {
                ready.countDown();
                start.await();
                return jobRepository.claimJob(savedJob.getId());
            });

            Future<Integer> secondWorker = executor.submit(() -> {
                ready.countDown();
                start.await();
                return jobRepository.claimJob(savedJob.getId());
            });

            assertTrue(ready.await(5, TimeUnit.SECONDS));

            start.countDown();

            int firstResult = firstWorker.get(10, TimeUnit.SECONDS);
            int secondResult = secondWorker.get(10, TimeUnit.SECONDS);

            assertEquals(1, firstResult + secondResult);
            assertTrue(
                    (firstResult == 1 && secondResult == 0)
                    || (firstResult == 0 && secondResult == 1)
            );

            Job updatedJob = jobRepository.findById(savedJob.getId())
                    .orElseThrow();

            assertEquals(JobStatus.PROCESSING, updatedJob.getStatus());

        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    @Transactional
    void shouldReturnOnlyUnpublishedOutboxEvents() {

        OutboxEvent pendingEvent =
                outboxRepository.save(
                        new OutboxEvent(101L, "JOB_CREATED")
                );

        OutboxEvent publishedEvent =
                new OutboxEvent(102L, "JOB_CREATED");

        publishedEvent.setPublishedAt(LocalDateTime.now());
        outboxRepository.save(publishedEvent);

        List<OutboxEvent> pendingEvents =
                outboxRepository.findPendingEvents(10);

        assertEquals(1, pendingEvents.size());
        assertEquals(
                pendingEvent.getJobId(),
                pendingEvents.get(0).getJobId()
        );
        assertNull(pendingEvents.get(0).getPublishedAt());
    }

    @TestConfiguration
    static class RollbackTestConfig {

        @Bean
        RollbackTestService rollbackTestService(
                JobCreationService jobCreationService) {
            return new RollbackTestService(jobCreationService);
        }
    }

    static class RollbackTestService {

        private final JobCreationService jobCreationService;

        RollbackTestService(JobCreationService jobCreationService) {
            this.jobCreationService = jobCreationService;
        }

        @Transactional
        public void createJobAndFail(Job job) {
            jobCreationService.createJob(job);

            throw new IllegalStateException("Simulated transaction failure");
        }
    }

    @Test
    void shouldRecoverStaleProcessingJobInPostgres() {

        Job job = createJob();
        job.setStatus(JobStatus.PROCESSING);
        job.setRetryCount(0);
        job.setProcessingStartedAt(
                LocalDateTime.now().minusMinutes(2)
        );

        Job savedJob = jobRepository.saveAndFlush(job);

        jobRecoveryService.recoverStaleJobs();

        Job recoveredJob = jobRepository.findById(savedJob.getId())
                .orElseThrow();

        assertEquals(JobStatus.PENDING, recoveredJob.getStatus());
        assertEquals(1, recoveredJob.getRetryCount());
        assertNull(recoveredJob.getProcessingStartedAt());

        List<OutboxEvent> events = outboxRepository.findAll();

        assertEquals(1, events.size());
        assertEquals(savedJob.getId(), events.get(0).getJobId());
        assertEquals("JOB_RECOVERED", events.get(0).getEventType());
        assertNull(events.get(0).getPublishedAt());
    }

    @Test
    void shouldMoveStaleJobToFailedWhenMaximumRetriesReached() {

        Job job = createJob();
        job.setStatus(JobStatus.PROCESSING);
        job.setRetryCount(2);
        job.setProcessingStartedAt(
                LocalDateTime.now().minusMinutes(2)
        );

        Job savedJob = jobRepository.saveAndFlush(job);

        jobRecoveryService.recoverStaleJobs();

        Job failedJob = jobRepository.findById(savedJob.getId())
                .orElseThrow();

        assertEquals(JobStatus.FAILED, failedJob.getStatus());
        assertEquals(3, failedJob.getRetryCount());
        assertNull(failedJob.getProcessingStartedAt());
        assertNotNull(failedJob.getErrorMessage());

        List<OutboxEvent> events = outboxRepository.findAll();

        assertEquals(1, events.size());
        assertEquals(savedJob.getId(), events.get(0).getJobId());
        assertEquals("JOB_FAILED", events.get(0).getEventType());
        assertNull(events.get(0).getPublishedAt());
    }

}
