
package com.jobprocessor.messaging;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import static org.mockito.ArgumentMatchers.any;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import org.mockito.junit.jupiter.MockitoExtension;

import com.jobprocessor.config.RabbitMQConfig;
import com.jobprocessor.entity.OutboxEvent;
import com.jobprocessor.repository.OutboxRepository;

@ExtendWith(MockitoExtension.class)
class OutboxPublisherTest {

    @Mock
    private OutboxRepository outboxRepository;

    @Mock
    private JobProducer jobProducer;

    @InjectMocks
    private OutboxPublisher outboxPublisher;

    @Test
    void shouldPublishJobCreatedEventToMainQueue() {

        OutboxEvent event = new OutboxEvent(101L, "JOB_CREATED");

        when(outboxRepository.findPendingEvents(10))
                .thenReturn(List.of(event));

        outboxPublisher.publishPendingEvents();

        verify(jobProducer).publishJob(
                101L,
                RabbitMQConfig.JOB_EXCHANGE,
                RabbitMQConfig.JOB_ROUTING_KEY
        );

        verify(outboxRepository).save(event);
        assertNotNull(event.getPublishedAt());
    }

    @Test
    void shouldPublishRecoveredJobToMainQueue() {

        OutboxEvent event = new OutboxEvent(102L, "JOB_RECOVERED");

        when(outboxRepository.findPendingEvents(10))
                .thenReturn(List.of(event));

        outboxPublisher.publishPendingEvents();

        verify(jobProducer).publishJob(
                102L,
                RabbitMQConfig.JOB_EXCHANGE,
                RabbitMQConfig.JOB_ROUTING_KEY
        );

        verify(outboxRepository).save(event);
        assertNotNull(event.getPublishedAt());
    }

    @Test
    void shouldPublishFailedJobToDlq() {

        OutboxEvent event = new OutboxEvent(103L, "JOB_FAILED");

        when(outboxRepository.findPendingEvents(10))
                .thenReturn(List.of(event));

        outboxPublisher.publishPendingEvents();

        verify(jobProducer).publishJob(
                103L,
                RabbitMQConfig.DLQ_EXCHANGE,
                RabbitMQConfig.DLQ_ROUTING_KEY
        );

        verify(outboxRepository).save(event);
        assertNotNull(event.getPublishedAt());
    }

    @Test
    void shouldDoNothingWhenNoPendingEventsExist() {

        when(outboxRepository.findPendingEvents(10))
                .thenReturn(List.of());

        outboxPublisher.publishPendingEvents();

        verifyNoInteractions(jobProducer);
        verify(outboxRepository, never()).save(any(OutboxEvent.class));
    }

    @Test
    void shouldNotMarkEventAsPublishedWhenPublishingFails() {

        OutboxEvent event = new OutboxEvent(104L, "JOB_CREATED");

        when(outboxRepository.findPendingEvents(10))
                .thenReturn(List.of(event));

        doThrow(new RuntimeException("RabbitMQ unavailable"))
                .when(jobProducer).publishJob(
                        104L,
                        RabbitMQConfig.JOB_EXCHANGE,
                        RabbitMQConfig.JOB_ROUTING_KEY
                );

        outboxPublisher.publishPendingEvents();

        verify(outboxRepository, never()).save(event);
        assertNull(event.getPublishedAt());
    }

    @Test
    void shouldContinuePublishingWhenOneEventFails() {

        OutboxEvent failedEvent =
                new OutboxEvent(105L, "JOB_CREATED");

        OutboxEvent successfulEvent =
                new OutboxEvent(106L, "JOB_RECOVERED");

        when(outboxRepository.findPendingEvents(10))
                .thenReturn(List.of(failedEvent, successfulEvent));

        doThrow(new RuntimeException("RabbitMQ unavailable"))
                .when(jobProducer).publishJob(
                        105L,
                        RabbitMQConfig.JOB_EXCHANGE,
                        RabbitMQConfig.JOB_ROUTING_KEY
                );

        outboxPublisher.publishPendingEvents();

        verify(outboxRepository, never()).save(failedEvent);
        verify(outboxRepository).save(successfulEvent);

        assertNull(failedEvent.getPublishedAt());
        assertNotNull(successfulEvent.getPublishedAt());
    }

    @Test
    void shouldNotPublishUnknownEventType() {

        OutboxEvent event =
                new OutboxEvent(107L, "UNKNOWN_EVENT");

        when(outboxRepository.findPendingEvents(10))
                .thenReturn(List.of(event));

        outboxPublisher.publishPendingEvents();

        verifyNoInteractions(jobProducer);
        verify(outboxRepository, never()).save(event);

        assertNull(event.getPublishedAt());
    }
}
