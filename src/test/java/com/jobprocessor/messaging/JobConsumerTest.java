
package com.jobprocessor.messaging;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessagePostProcessor;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

import com.jobprocessor.config.RabbitMQConfig;
import com.jobprocessor.entity.Job;
import com.jobprocessor.entity.JobStatus;
import com.jobprocessor.repository.JobRepository;
import com.jobprocessor.service.JobClaimService;

@ExtendWith(MockitoExtension.class)
class JobConsumerTest {

    @Mock
    private JobRepository jobRepository;

    @Mock
    private RabbitTemplate rabbitTemplate;

    @Mock
    private JobClaimService jobClaimService;

    @InjectMocks
    private JobConsumer jobConsumer;

    @Test
    void shouldIgnoreDuplicateMessageWhenJobCannotBeClaimed() {

        Long jobId = 101L;

        when(jobClaimService.claimJob(jobId))
                .thenReturn(Optional.empty());

        jobConsumer.processJob(jobId);

        verify(jobClaimService).claimJob(jobId);
        verify(jobRepository, never()).findById(jobId);
        verifyNoInteractions(rabbitTemplate);
    }

    @Test
    void shouldCompleteJobWhenProcessingSucceeds() {

        Long jobId = 102L;
        Long executionToken = 1L;

        Job job = new Job();
        job.setTaskName("SEND_EMAIL");
        job.setPayload("{\"to\":\"test@example.com\"}");
        job.setRetryCount(0);

        when(jobClaimService.claimJob(jobId))
                .thenReturn(Optional.of(executionToken));

        when(jobRepository.findById(jobId))
                .thenReturn(Optional.of(job));

        when(jobRepository.completeJob(jobId, executionToken))
                .thenReturn(1);

        jobConsumer.processJob(jobId);

        verify(jobRepository).completeJob(jobId, executionToken);
        verify(jobRepository, never()).updateFailedJob(
                eq(jobId),
                eq(executionToken),
                any(),
                any(),
                any()
        );

        verifyNoInteractions(rabbitTemplate);
    }

    @Test
    void shouldScheduleRetryWhenJobProcessingFails() {

        Long jobId = 103L;
        Long executionToken = 1L;

        Job job = new Job();
        job.setTaskName("FAIL_TEST");
        job.setRetryCount(0);

        when(jobClaimService.claimJob(jobId))
                .thenReturn(Optional.of(executionToken));

        when(jobRepository.findById(jobId))
                .thenReturn(Optional.of(job));

        when(jobRepository.updateFailedJob(
                jobId,
                executionToken,
                JobStatus.PENDING,
                1,
                "Simulated processing failure"
        )).thenReturn(1);

        jobConsumer.processJob(jobId);

        verify(jobRepository).updateFailedJob(
                jobId,
                executionToken,
                JobStatus.PENDING,
                1,
                "Simulated processing failure"
        );

        verify(rabbitTemplate).convertAndSend(
                eq(RabbitMQConfig.RETRY_EXCHANGE),
                eq(RabbitMQConfig.RETRY_ROUTING_KEY),
                eq(jobId),
                any(MessagePostProcessor.class)
        );
    }

    @Test
    void shouldMoveJobToDlqWhenMaximumRetriesReached() {

        Long jobId = 104L;
        Long executionToken = 1L;

        Job job = new Job();
        job.setTaskName("FAIL_TEST");
        job.setRetryCount(2);

        when(jobClaimService.claimJob(jobId))
                .thenReturn(Optional.of(executionToken));

        when(jobRepository.findById(jobId))
                .thenReturn(Optional.of(job));

        when(jobRepository.updateFailedJob(
                jobId,
                executionToken,
                JobStatus.FAILED,
                3,
                "Simulated processing failure"
        )).thenReturn(1);

        jobConsumer.processJob(jobId);

        verify(jobRepository).updateFailedJob(
                jobId,
                executionToken,
                JobStatus.FAILED,
                3,
                "Simulated processing failure"
        );

        verify(rabbitTemplate).convertAndSend(
                eq(RabbitMQConfig.DLQ_EXCHANGE),
                eq(RabbitMQConfig.DLQ_ROUTING_KEY),
                eq(jobId),
                any(MessagePostProcessor.class)
        );

        verify(rabbitTemplate, never()).convertAndSend(
                eq(RabbitMQConfig.RETRY_EXCHANGE),
                eq(RabbitMQConfig.RETRY_ROUTING_KEY),
                eq(jobId),
                any(MessagePostProcessor.class)
        );
    }

    @Test
    void shouldNotCompleteJobWhenWorkerIsStale() {

        Long jobId = 105L;
        Long executionToken = 1L;

        Job job = new Job();
        job.setTaskName("SEND_EMAIL");

        when(jobClaimService.claimJob(jobId))
                .thenReturn(Optional.of(executionToken));

        when(jobRepository.findById(jobId))
                .thenReturn(Optional.of(job));

        // Zero rows means this worker no longer owns the job.
        when(jobRepository.completeJob(jobId, executionToken))
                .thenReturn(0);

        jobConsumer.processJob(jobId);

        verify(jobRepository).completeJob(jobId, executionToken);
        verify(jobRepository, never()).updateFailedJob(
                eq(jobId),
                eq(executionToken),
                any(),
                any(),
                any()
        );

        verifyNoInteractions(rabbitTemplate);
    }

    @Test
    void shouldNotRetryOrSendToDlqWhenWorkerIsStale() {

        Long jobId = 106L;
        Long executionToken = 1L;

        Job job = new Job();
        job.setTaskName("FAIL_TEST");
        job.setRetryCount(0);

        when(jobClaimService.claimJob(jobId))
                .thenReturn(Optional.of(executionToken));

        when(jobRepository.findById(jobId))
                .thenReturn(Optional.of(job));

        // The guarded update rejects the stale worker.
        when(jobRepository.updateFailedJob(
                jobId,
                executionToken,
                JobStatus.PENDING,
                1,
                "Simulated processing failure"
        )).thenReturn(0);

        jobConsumer.processJob(jobId);

        verify(jobRepository).updateFailedJob(
                jobId,
                executionToken,
                JobStatus.PENDING,
                1,
                "Simulated processing failure"
        );

        verifyNoInteractions(rabbitTemplate);
    }

    @Test
    void shouldPublishPersistentMessageToRetryQueue() {

        Long jobId = 107L;
        Long executionToken = 1L;

        Job job = new Job();
        job.setTaskName("FAIL_TEST");
        job.setRetryCount(0);

        when(jobClaimService.claimJob(jobId))
                .thenReturn(Optional.of(executionToken));

        when(jobRepository.findById(jobId))
                .thenReturn(Optional.of(job));

        when(jobRepository.updateFailedJob(
                jobId,
                executionToken,
                JobStatus.PENDING,
                1,
                "Simulated processing failure"
        )).thenReturn(1);

        jobConsumer.processJob(jobId);

        ArgumentCaptor<MessagePostProcessor> captor =
                ArgumentCaptor.forClass(MessagePostProcessor.class);

        verify(rabbitTemplate).convertAndSend(
                eq(RabbitMQConfig.RETRY_EXCHANGE),
                eq(RabbitMQConfig.RETRY_ROUTING_KEY),
                eq(jobId),
                captor.capture()
        );

        Message message = new Message(
                new byte[0],
                new MessageProperties()
        );

        Message processedMessage =
                captor.getValue().postProcessMessage(message);

        assertEquals(
                MessageDeliveryMode.PERSISTENT,
                processedMessage.getMessageProperties().getDeliveryMode()
        );
    }

    @Test
    void shouldPublishPersistentMessageToDlq() {

        Long jobId = 108L;
        Long executionToken = 1L;

        Job job = new Job();
        job.setTaskName("FAIL_TEST");
        job.setRetryCount(2);

        when(jobClaimService.claimJob(jobId))
                .thenReturn(Optional.of(executionToken));

        when(jobRepository.findById(jobId))
                .thenReturn(Optional.of(job));

        when(jobRepository.updateFailedJob(
                jobId,
                executionToken,
                JobStatus.FAILED,
                3,
                "Simulated processing failure"
        )).thenReturn(1);

        jobConsumer.processJob(jobId);

        ArgumentCaptor<MessagePostProcessor> captor =
                ArgumentCaptor.forClass(MessagePostProcessor.class);

        verify(rabbitTemplate).convertAndSend(
                eq(RabbitMQConfig.DLQ_EXCHANGE),
                eq(RabbitMQConfig.DLQ_ROUTING_KEY),
                eq(jobId),
                captor.capture()
        );

        Message message = new Message(
                new byte[0],
                new MessageProperties()
        );

        Message processedMessage =
                captor.getValue().postProcessMessage(message);

        assertEquals(
                MessageDeliveryMode.PERSISTENT,
                processedMessage.getMessageProperties().getDeliveryMode()
        );
    }
}
