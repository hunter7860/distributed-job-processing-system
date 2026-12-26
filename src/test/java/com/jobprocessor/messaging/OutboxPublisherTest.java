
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

    // Test 1: Successfully publish an event
    @Test
    void shouldPublishPendingEventsAndMarkThemAsPublished() {

        OutboxEvent event = new OutboxEvent(101L, "JOB_CREATED");

        when(outboxRepository.findPendingEvents(10))
                .thenReturn(List.of(event));

        outboxPublisher.publishPendingEvents();

        verify(outboxRepository).findPendingEvents(10);
        verify(jobProducer).publishJob(101L);
        verify(outboxRepository).save(event);

        assertNotNull(event.getPublishedAt());
    }

    // Test 2: Handle an empty outbox
    @Test
    void shouldDoNothingWhenNoPendingEventsExist() {

        when(outboxRepository.findPendingEvents(10))
                .thenReturn(List.of());

        outboxPublisher.publishPendingEvents();

        verify(outboxRepository).findPendingEvents(10);
        verifyNoInteractions(jobProducer);
        verify(outboxRepository, never()).save(any(OutboxEvent.class));
    }

    // Test 3: Do not mark an event as published when publishing fails
    @Test
    void shouldNotMarkEventAsPublishedWhenPublishingFails() {

        OutboxEvent event = new OutboxEvent(102L, "JOB_CREATED");

        when(outboxRepository.findPendingEvents(10))
                .thenReturn(List.of(event));

        doThrow(new RuntimeException("RabbitMQ unavailable"))
                .when(jobProducer).publishJob(102L);

        outboxPublisher.publishPendingEvents();

        verify(jobProducer).publishJob(102L);
        verify(outboxRepository, never()).save(any(OutboxEvent.class));

        assertNull(event.getPublishedAt());
    }

    // Test 4: Continue processing other events when one event fails
    @Test
    void shouldContinuePublishingWhenOneEventFails() {

        OutboxEvent failedEvent =
                new OutboxEvent(103L, "JOB_CREATED");

        OutboxEvent successfulEvent =
                new OutboxEvent(104L, "JOB_CREATED");

        when(outboxRepository.findPendingEvents(10))
                .thenReturn(List.of(failedEvent, successfulEvent));

        doThrow(new RuntimeException("RabbitMQ unavailable"))
                .when(jobProducer).publishJob(103L);

        outboxPublisher.publishPendingEvents();

        verify(jobProducer).publishJob(103L);
        verify(jobProducer).publishJob(104L);

        verify(outboxRepository, never()).save(failedEvent);
        verify(outboxRepository).save(successfulEvent);

        assertNull(failedEvent.getPublishedAt());
        assertNotNull(successfulEvent.getPublishedAt());
    }
}
