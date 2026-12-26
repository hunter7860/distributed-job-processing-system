
package com.jobprocessor.messaging;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.jobprocessor.config.RabbitMQConfig;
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

   
    @Transactional
    public void publishPendingEvents() {

        List<OutboxEvent> events =
                outboxRepository.findPendingEvents(10);

        for (OutboxEvent event : events) {

            try {
                switch (event.getEventType()) {

                    case "JOB_CREATED", "JOB_RECOVERED" ->
                        jobProducer.publishJob(
                                event.getJobId(),
                                RabbitMQConfig.JOB_EXCHANGE,
                                RabbitMQConfig.JOB_ROUTING_KEY
                        );

                    case "JOB_FAILED" ->
                        jobProducer.publishJob(
                                event.getJobId(),
                                RabbitMQConfig.DLQ_EXCHANGE,
                                RabbitMQConfig.DLQ_ROUTING_KEY
                        );

                    default -> throw new IllegalArgumentException(
                            "Unknown outbox event type: " + event.getEventType()
                    );
                }

                event.setPublishedAt(LocalDateTime.now());
                outboxRepository.save(event);

                System.out.println(
                        "Outbox event published: "
                                + event.getEventType()
                                + ", job: " + event.getJobId()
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
