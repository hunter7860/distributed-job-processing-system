
package com.jobprocessor.service;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import org.mockito.junit.jupiter.MockitoExtension;

import com.jobprocessor.entity.Job;
import com.jobprocessor.repository.JobRepository;

@ExtendWith(MockitoExtension.class)
class JobClaimServiceTest {

    @Mock
    private JobRepository jobRepository;

    @InjectMocks
    private JobClaimService jobClaimService;

    private Long jobId;

    @BeforeEach
    void setUp() {
        jobId = 1L;
    }

    @Test
    void shouldClaimJobAndReturnExecutionToken() {

        Job job = new Job();
        job.setExecutionToken(1L);

        when(jobRepository.claimJob(jobId)).thenReturn(1);
        when(jobRepository.findById(jobId)).thenReturn(Optional.of(job));

        Optional<Long> result = jobClaimService.claimJob(jobId);

        assertTrue(result.isPresent());
        assertEquals(1L, result.get());

        verify(jobRepository).claimJob(jobId);
        verify(jobRepository).findById(jobId);
    }

    @Test
    void shouldReturnEmptyWhenJobCannotBeClaimed() {

        when(jobRepository.claimJob(jobId)).thenReturn(0);

        Optional<Long> result = jobClaimService.claimJob(jobId);

        assertTrue(result.isEmpty());

        verify(jobRepository).claimJob(jobId);
        verify(jobRepository, never()).findById(jobId);
    }

    @Test
    void shouldReturnEmptyWhenJobIsNotFoundAfterClaim() {

        when(jobRepository.claimJob(jobId)).thenReturn(1);
        when(jobRepository.findById(jobId)).thenReturn(Optional.empty());

        Optional<Long> result = jobClaimService.claimJob(jobId);

        assertTrue(result.isEmpty());

        verify(jobRepository).claimJob(jobId);
        verify(jobRepository).findById(jobId);
    }

    @Test
    void shouldReturnUpdatedExecutionToken() {

        Job job = new Job();
        job.setExecutionToken(5L);

        when(jobRepository.claimJob(jobId)).thenReturn(1);
        when(jobRepository.findById(jobId)).thenReturn(Optional.of(job));

        Optional<Long> result = jobClaimService.claimJob(jobId);

        assertEquals(Optional.of(5L), result);
    }
}
