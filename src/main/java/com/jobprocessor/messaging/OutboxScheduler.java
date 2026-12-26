package com.jobprocessor.messaging;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(
        name = "job.scheduling.enabled",
        havingValue = "true",
        matchIfMissing = true
)
public class OutboxScheduler {

    private final OutboxPublisher outboxPublisher;

    public OutboxScheduler(OutboxPublisher outboxPublisher) {
        this.outboxPublisher = outboxPublisher;
    }

    @Scheduled(fixedDelay = 5000)
    public void publishPendingEvents() {
        outboxPublisher.publishPendingEvents();
    }
}