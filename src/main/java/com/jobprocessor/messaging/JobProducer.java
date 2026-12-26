
package com.jobprocessor.messaging;

import java.util.UUID;
import java.util.concurrent.TimeUnit;

import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

import com.jobprocessor.config.RabbitMQConfig;

@Component
public class JobProducer {

    private final RabbitTemplate rabbitTemplate;

    public JobProducer(RabbitTemplate rabbitTemplate) {
        this.rabbitTemplate = rabbitTemplate;
    }

    public void publishJob(Long jobId) {
        publishJob(
                jobId,
                RabbitMQConfig.JOB_EXCHANGE,
                RabbitMQConfig.JOB_ROUTING_KEY
        );
    }

    public void publishJob(
            Long jobId,
            String exchange,
            String routingKey) {

        CorrelationData correlationData =
                new CorrelationData(UUID.randomUUID().toString());

        rabbitTemplate.convertAndSend(
                exchange,
                routingKey,
                jobId,
                message -> {
                    message.getMessageProperties()
                            .setDeliveryMode(
                                    org.springframework.amqp.core.MessageDeliveryMode.PERSISTENT
                            );
                    return message;
                },
                correlationData
        );

        try {
            CorrelationData.Confirm confirm =
                    correlationData.getFuture().get(5, TimeUnit.SECONDS);

            if (!confirm.ack()) {
                throw new IllegalStateException(
                        "RabbitMQ rejected message: " + confirm.reason()
                );
            }

            System.out.println(
                    "RabbitMQ confirmed job: " + jobId
            );

        } catch (Exception e) {
            throw new RuntimeException(
                    "Failed to confirm publishing job: " + jobId, e
            );
        }
    }
}
