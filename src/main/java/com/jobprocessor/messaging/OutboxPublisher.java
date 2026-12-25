
package com.jobprocessor.messaging;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.jobprocessor.entity.OutboxEvent;
import com.jobprocessor.repository.OutboxRepository;

@Component
public class OutboxPublisher {

    private final OutboxRepository outboxRepository;
    private final JobProducer jobProducer;

    public OutboxPublisher(
            OutboxRepository outboxRepository,
            JobProducer jobProducer) {
        this.outboxRepository = outboxRepository;
        this.jobProducer = jobProducer;
    }

    @Scheduled(fixedDelay = 5000)
    @Transactional
    public void publishPendingEvents() {

        List<OutboxEvent> events =
                outboxRepository.findPendingEvents(10);

        for (OutboxEvent event : events) {

            try {
                jobProducer.publishJob(event.getJobId());

                event.setPublishedAt(LocalDateTime.now());
                outboxRepository.save(event);

                System.out.println(
                        "Outbox event published for job: " + event.getJobId()
                );

            } catch (Exception e) {
                System.err.println(
                        "Failed to publish outbox event "
                                + event.getId() + ": " + e.getMessage()
                );
            }
        }
    }
}
