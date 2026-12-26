
package com.jobprocessor.service;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import static org.mockito.ArgumentMatchers.any;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import com.jobprocessor.entity.Job;
import com.jobprocessor.entity.JobStatus;
import com.jobprocessor.exception.JobNotFoundException;
import com.jobprocessor.repository.JobRepository;

@ExtendWith(MockitoExtension.class)
class JobServiceTest {

    @Mock
    private JobRepository jobRepository;

    @Mock
    private JobCreationService jobCreationService;

    @InjectMocks
    private JobService jobService;

    private Job job;

    @BeforeEach
    void setUp() {
        job = new Job();
        job.setTaskName("SEND_EMAIL");
        job.setPayload("{\"to\":\"test@example.com\"}");
    }

    @Test
    void shouldCreateNewJobWhenIdempotencyKeyIsAbsent() {

        when(jobCreationService.createJob(job))
                .thenReturn(new JobCreationResult(job, true));

        JobCreationResult result = jobService.createJob(job);

        assertTrue(result.created());
        assertEquals(job, result.job());

        verify(jobCreationService, times(1)).createJob(job);
        verify(jobRepository, never()).findByIdempotencyKey(any());
    }
    @Test
    void shouldReturnExistingJobWhenIdempotencyKeyAlreadyExists() {

        job.setIdempotencyKey("duplicate-test-001");

        when(jobCreationService.createJob(job))
                .thenThrow(new org.springframework.dao.DataIntegrityViolationException(
                        "Duplicate idempotency key"));

        when(jobRepository.findByIdempotencyKey("duplicate-test-001"))
                .thenReturn(java.util.Optional.of(job));

        JobCreationResult result = jobService.createJob(job);

        assertTrue(!result.created());
        assertEquals(job, result.job());

        verify(jobCreationService, times(1)).createJob(job);
        verify(jobRepository, times(1))
                .findByIdempotencyKey("duplicate-test-001");
    }

    @Test
    void shouldRethrowExceptionWhenExistingJobIsNotFound() {

        job.setIdempotencyKey("duplicate-test-002");

        org.springframework.dao.DataIntegrityViolationException exception =
                new org.springframework.dao.DataIntegrityViolationException(
                        "Database constraint violation");

        when(jobCreationService.createJob(job))
                .thenThrow(exception);

        when(jobRepository.findByIdempotencyKey("duplicate-test-002"))
                .thenReturn(java.util.Optional.empty());

        DataIntegrityViolationException thrown = assertThrows(
                DataIntegrityViolationException.class,
                () -> jobService.createJob(job)
        );

        assertEquals(exception, thrown);
    }
    @Test
    void shouldReturnJobWhenIdExists() {

        when(jobRepository.findById(1L))
                .thenReturn(Optional.of(job));

        Job result = jobService.getJobById(1L);

        assertNotNull(result);
        assertEquals(job, result);

        verify(jobRepository, times(1)).findById(1L);
    }
    @Test
    void shouldThrowExceptionWhenJobDoesNotExist() {

        when(jobRepository.findById(999L))
                .thenReturn(Optional.empty());

        assertThrows(
                JobNotFoundException.class,
                () -> jobService.getJobById(999L)
        );

        verify(jobRepository, times(1)).findById(999L);
    }

    @Test
    void shouldReturnAllJobsWhenStatusIsNull() {

        Pageable pageable = PageRequest.of(0, 10);

        Page<Job> expectedPage = new PageImpl<>(List.of(job));

        when(jobRepository.findAll(pageable))
                .thenReturn(expectedPage);

        Page<Job> result = jobService.getAllJobs(null, pageable);

        assertEquals(1, result.getTotalElements());
        assertEquals(job, result.getContent().get(0));

        verify(jobRepository, times(1)).findAll(pageable);
        verify(jobRepository, never()).findByStatus(any(), any());
    }
    @Test
    void shouldReturnJobsFilteredByStatus() {

        Pageable pageable = PageRequest.of(0, 10);

        job.setStatus(JobStatus.PENDING);

        Page<Job> expectedPage = new PageImpl<>(List.of(job));

        when(jobRepository.findByStatus(JobStatus.PENDING, pageable))
                .thenReturn(expectedPage);

        Page<Job> result = jobService.getAllJobs(
                JobStatus.PENDING, pageable
        );

        assertEquals(1, result.getTotalElements());
        assertEquals(JobStatus.PENDING, result.getContent().get(0).getStatus());

        verify(jobRepository, times(1))
                .findByStatus(JobStatus.PENDING, pageable);

        verify(jobRepository, never()).findAll(pageable);
    }
}
