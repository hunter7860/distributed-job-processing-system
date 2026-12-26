package com.jobprocessor.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import static org.mockito.ArgumentMatchers.any;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import org.mockito.junit.jupiter.MockitoExtension;

import com.jobprocessor.entity.Job;
import com.jobprocessor.entity.OutboxEvent;
import com.jobprocessor.repository.JobRepository;
import com.jobprocessor.repository.OutboxRepository;

@ExtendWith(MockitoExtension.class)
class JobCreationServiceTest {

    @Mock
    private JobRepository jobRepository;

    @Mock
    private OutboxRepository outboxRepository;

    @InjectMocks
    private JobCreationService jobCreationService;

    @Test
    void shouldSaveJobAndCreateOutboxEvent() {

        Job job = new Job();
        job.setTaskName("SEND_EMAIL");
        job.setPayload("{\"to\":\"test@example.com\"}");

        Job savedJob = new Job();
        savedJob.setTaskName("SEND_EMAIL");
        savedJob.setPayload("{\"to\":\"test@example.com\"}");

        when(jobRepository.saveAndFlush(job)).thenReturn(savedJob);

        JobCreationResult result = jobCreationService.createJob(job);

        assertEquals(savedJob, result.job());
        assertTrue(result.created());

        verify(jobRepository).saveAndFlush(job);
        verify(outboxRepository).save(any(OutboxEvent.class));
    }

    @Test
    void shouldNotCreateOutboxEventWhenJobSaveFails() {

        Job job = new Job();
        job.setTaskName("SEND_EMAIL");
        job.setPayload("{\"to\":\"test@example.com\"}");

        when(jobRepository.saveAndFlush(job))
                .thenThrow(new RuntimeException("Database error"));

        RuntimeException exception = assertThrows(
                RuntimeException.class,
                () -> jobCreationService.createJob(job)
        );

        assertEquals("Database error", exception.getMessage());

        verify(outboxRepository, org.mockito.Mockito.never())
                .save(any(OutboxEvent.class));
    }
}