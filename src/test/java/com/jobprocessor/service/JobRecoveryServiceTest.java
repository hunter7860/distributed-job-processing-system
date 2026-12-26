
package com.jobprocessor.service;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import com.jobprocessor.entity.Job;
import com.jobprocessor.entity.JobStatus;
import com.jobprocessor.entity.OutboxEvent;
import com.jobprocessor.repository.JobRepository;
import com.jobprocessor.repository.OutboxRepository;

@ExtendWith(MockitoExtension.class)
class JobRecoveryServiceTest {

    @Mock
    private JobRepository jobRepository;

    @Mock
    private OutboxRepository outboxRepository;

    @InjectMocks
    private JobRecoveryService jobRecoveryService;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(
                jobRecoveryService,
                "timeoutSeconds",
                60L
        );
    }

    @Test
    void shouldRecoverStaleJobWhenRetryCountIsBelowMaximum() {

        Job job = new Job();
        job.setTaskName("EMAIL");
        job.setStatus(JobStatus.PROCESSING);
        job.setRetryCount(0);
        job.setProcessingStartedAt(LocalDateTime.now().minusMinutes(2));

        when(jobRepository.findStaleJobs(
                any(LocalDateTime.class), eq(10)))
                .thenReturn(List.of(job));

        jobRecoveryService.recoverStaleJobs();

        assertEquals(JobStatus.PENDING, job.getStatus());
        assertEquals(1, job.getRetryCount());
        assertNull(job.getProcessingStartedAt());
        assertNotNull(job.getErrorMessage());

        ArgumentCaptor<OutboxEvent> captor =
                ArgumentCaptor.forClass(OutboxEvent.class);

        verify(outboxRepository).save(captor.capture());

        assertEquals("JOB_RECOVERED", captor.getValue().getEventType());

        verify(jobRepository).save(job);
    }

    @Test
    void shouldMarkJobFailedWhenMaximumRetriesReached() {

        Job job = new Job();
        job.setTaskName("EMAIL");
        job.setStatus(JobStatus.PROCESSING);
        job.setRetryCount(2);
        job.setProcessingStartedAt(LocalDateTime.now().minusMinutes(2));

        when(jobRepository.findStaleJobs(
                any(LocalDateTime.class), eq(10)))
                .thenReturn(List.of(job));

        jobRecoveryService.recoverStaleJobs();

        assertEquals(JobStatus.FAILED, job.getStatus());
        assertEquals(3, job.getRetryCount());
        assertNull(job.getProcessingStartedAt());
        assertNotNull(job.getErrorMessage());

        ArgumentCaptor<OutboxEvent> captor =
                ArgumentCaptor.forClass(OutboxEvent.class);

        verify(outboxRepository).save(captor.capture());

        assertEquals("JOB_FAILED", captor.getValue().getEventType());

        verify(jobRepository).save(job);
    }

    @Test
    void shouldHandleNullRetryCount() {

        Job job = new Job();
        job.setTaskName("EMAIL");
        job.setStatus(JobStatus.PROCESSING);
        job.setRetryCount(null);
        job.setProcessingStartedAt(LocalDateTime.now().minusMinutes(2));

        when(jobRepository.findStaleJobs(
                any(LocalDateTime.class), eq(10)))
                .thenReturn(List.of(job));

        jobRecoveryService.recoverStaleJobs();

        assertEquals(JobStatus.PENDING, job.getStatus());
        assertEquals(1, job.getRetryCount());

        verify(outboxRepository).save(any(OutboxEvent.class));
        verify(jobRepository).save(job);
    }

    @Test
    void shouldDoNothingWhenNoStaleJobsExist() {

        when(jobRepository.findStaleJobs(
                any(LocalDateTime.class), eq(10)))
                .thenReturn(List.of());

        jobRecoveryService.recoverStaleJobs();

        verify(jobRepository, never()).save(any(Job.class));
        verify(outboxRepository, never()).save(any(OutboxEvent.class));
    }
}
