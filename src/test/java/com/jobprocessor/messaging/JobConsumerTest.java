
package com.jobprocessor.messaging;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

import com.jobprocessor.config.RabbitMQConfig;
import com.jobprocessor.entity.Job;
import com.jobprocessor.entity.JobStatus;
import com.jobprocessor.repository.JobRepository;

@ExtendWith(MockitoExtension.class)
class JobConsumerTest {

    @Mock
    private JobRepository jobRepository;

    @Mock
    private RabbitTemplate rabbitTemplate;

    @InjectMocks
    private JobConsumer jobConsumer;

    @Test
    void shouldIgnoreDuplicateMessageWhenJobCannotBeClaimed() {

        Long jobId = 101L;

        // Job is already claimed or is not pending.
        when(jobRepository.claimJob(jobId)).thenReturn(0);

        jobConsumer.processJob(jobId);

        // Verify that the job was not fetched.
        verify(jobRepository, never()).findById(jobId);

        // Verify that no job status was saved.
        verify(jobRepository, never()).save(any());

        // Verify that no retry or DLQ message was published.
        verifyNoInteractions(rabbitTemplate);
    }

    @Test
    void shouldMarkJobAsCompletedWhenProcessingSucceeds() {

        Long jobId = 102L;

        Job job = new Job();
        job.setTaskName("SEND_EMAIL");
        job.setPayload("{\"to\":\"test@example.com\"}");
        job.setStatus(JobStatus.PENDING);
        job.setRetryCount(0);
        job.setErrorMessage("Previous error");

        when(jobRepository.claimJob(jobId)).thenReturn(1);
        when(jobRepository.findById(jobId)).thenReturn(java.util.Optional.of(job));

        jobConsumer.processJob(jobId);

        assertEquals(JobStatus.COMPLETED, job.getStatus());
        assertEquals(null, job.getErrorMessage());

        verify(jobRepository).save(job);
        verifyNoInteractions(rabbitTemplate);
    }
    @Test
    void shouldScheduleRetryWhenJobProcessingFails() {

        Long jobId = 103L;

        Job job = new Job();
        job.setTaskName("FAIL_TEST");
        job.setPayload("{\"test\":\"retry\"}");
        job.setStatus(JobStatus.PENDING);
        job.setRetryCount(0);

        when(jobRepository.claimJob(jobId)).thenReturn(1);
        when(jobRepository.findById(jobId))
                .thenReturn(Optional.of(job));

        jobConsumer.processJob(jobId);

        assertEquals(1, job.getRetryCount());
        assertEquals(JobStatus.PENDING, job.getStatus());
        assertEquals("Simulated processing failure", job.getErrorMessage());

        verify(rabbitTemplate).convertAndSend(
                eq(RabbitMQConfig.RETRY_EXCHANGE),
                eq(RabbitMQConfig.RETRY_ROUTING_KEY),
                eq(jobId),
                any(org.springframework.amqp.core.MessagePostProcessor.class)
        );

        verify(jobRepository).save(job);
    }
    @Test
    void shouldMoveJobToDlqWhenMaximumRetriesReached() {

        Long jobId = 104L;

        Job job = new Job();
        job.setTaskName("FAIL_TEST");
        job.setPayload("{\"test\":\"dlq\"}");
        job.setStatus(JobStatus.PENDING);
        job.setRetryCount(2);

        when(jobRepository.claimJob(jobId)).thenReturn(1);
        when(jobRepository.findById(jobId))
                .thenReturn(Optional.of(job));

        jobConsumer.processJob(jobId);

        assertEquals(3, job.getRetryCount());
        assertEquals(JobStatus.FAILED, job.getStatus());
        assertEquals("Simulated processing failure", job.getErrorMessage());

        verify(rabbitTemplate).convertAndSend(
                eq(RabbitMQConfig.DLQ_EXCHANGE),
                eq(RabbitMQConfig.DLQ_ROUTING_KEY),
                eq(jobId),
                any(org.springframework.amqp.core.MessagePostProcessor.class)
        );

        verify(rabbitTemplate, never()).convertAndSend(
                eq(RabbitMQConfig.RETRY_EXCHANGE),
                eq(RabbitMQConfig.RETRY_ROUTING_KEY),
                eq(jobId),
                any(org.springframework.amqp.core.MessagePostProcessor.class)
        );

        verify(jobRepository).save(job);
    }
    @Test
    void shouldPublishPersistentMessageToRetryQueue() {

        Long jobId = 105L;

        Job job = new Job();
        job.setTaskName("FAIL_TEST");
        job.setStatus(JobStatus.PENDING);
        job.setRetryCount(0);

        when(jobRepository.claimJob(jobId)).thenReturn(1);
        when(jobRepository.findById(jobId))
                .thenReturn(Optional.of(job));

        jobConsumer.processJob(jobId);

        org.mockito.ArgumentCaptor<org.springframework.amqp.core.MessagePostProcessor>
                captor = org.mockito.ArgumentCaptor.forClass(
                        org.springframework.amqp.core.MessagePostProcessor.class
                );

        verify(rabbitTemplate).convertAndSend(
                eq(RabbitMQConfig.RETRY_EXCHANGE),
                eq(RabbitMQConfig.RETRY_ROUTING_KEY),
                eq(jobId),
                captor.capture()
        );

        org.springframework.amqp.core.Message message =
                new org.springframework.amqp.core.Message(
                        new byte[0],
                        new org.springframework.amqp.core.MessageProperties()
                );

        org.springframework.amqp.core.Message processedMessage =
                captor.getValue().postProcessMessage(message);

        assertEquals(
                org.springframework.amqp.core.MessageDeliveryMode.PERSISTENT,
                processedMessage.getMessageProperties().getDeliveryMode()
        );
    }
    @Test
    void shouldPublishPersistentMessageToDlq() {

        Long jobId = 106L;

        Job job = new Job();
        job.setTaskName("FAIL_TEST");
        job.setStatus(JobStatus.PENDING);
        job.setRetryCount(2);

        when(jobRepository.claimJob(jobId)).thenReturn(1);
        when(jobRepository.findById(jobId))
                .thenReturn(Optional.of(job));

        jobConsumer.processJob(jobId);

        org.mockito.ArgumentCaptor<org.springframework.amqp.core.MessagePostProcessor>
                captor = org.mockito.ArgumentCaptor.forClass(
                        org.springframework.amqp.core.MessagePostProcessor.class
                );

        verify(rabbitTemplate).convertAndSend(
                eq(RabbitMQConfig.DLQ_EXCHANGE),
                eq(RabbitMQConfig.DLQ_ROUTING_KEY),
                eq(jobId),
                captor.capture()
        );

        org.springframework.amqp.core.Message message =
                new org.springframework.amqp.core.Message(
                        new byte[0],
                        new org.springframework.amqp.core.MessageProperties()
                );

        org.springframework.amqp.core.Message processedMessage =
                captor.getValue().postProcessMessage(message);

        assertEquals(
                org.springframework.amqp.core.MessageDeliveryMode.PERSISTENT,
                processedMessage.getMessageProperties().getDeliveryMode()
        );
    }
}