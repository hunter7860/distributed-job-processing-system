
package com.jobprocessor.messaging;

import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

import com.jobprocessor.config.RabbitMQConfig;
import com.jobprocessor.entity.Job;
import com.jobprocessor.entity.JobStatus;
import com.jobprocessor.repository.JobRepository;

@Component
public class JobConsumer {

    private final JobRepository jobRepository;
    private static final int MAX_RETRIES = 3;

    private final RabbitTemplate rabbitTemplate;

    public JobConsumer(JobRepository jobRepository, RabbitTemplate rabbitTemplate) {
    this.jobRepository = jobRepository;
    this.rabbitTemplate = rabbitTemplate;
    }

    @RabbitListener(queues = RabbitMQConfig.JOB_QUEUE)
    public void processJob(Long jobId) {

        System.out.println("Received job ID: " + jobId);

        // Step 1: Atomically claim the job
        int updatedRows = jobRepository.claimJob(jobId);

        if (updatedRows == 0) {
            System.out.println(
                    "Job cannot be claimed. It may not exist or is already being processed: " + jobId
            );
            return;
        }

        // Step 2: Fetch the claimed job
        Job job = jobRepository.findById(jobId).orElse(null);

        if (job == null) {
            System.err.println("Job disappeared after claiming: " + jobId);
            return;
        }

        job.setErrorMessage(null);
        System.out.println("Processing job: " + job.getTaskName());

        try {
            // Step 3: Execute the task
            System.out.println("Executing task...");

            // Temporary condition to test failure handling
            if ("FAIL_TEST".equals(job.getTaskName())) {
                throw new IllegalStateException("Simulated processing failure");
            }
            // Actual task execution will go here.

            // Step 4: Mark job as COMPLETED
            job.setStatus(JobStatus.COMPLETED);
            job.setErrorMessage(null);

            jobRepository.save(job);

            System.out.println("Job completed: " + jobId);

        } catch (Exception e) {

            // Increment the number of failed attempts
            job.setRetryCount(
                (job.getRetryCount() == null ? 0 : job.getRetryCount()) + 1
            );

            String error = e.getMessage();

            if (error == null || error.isBlank()) {
                error = e.getClass().getSimpleName();
            }

            job.setErrorMessage(error);

            if (job.getRetryCount() < MAX_RETRIES) {

                // Schedule another attempt after 5 seconds
                job.setStatus(JobStatus.PENDING);

                publishPersistentMessage(
                        RabbitMQConfig.RETRY_EXCHANGE,
                        RabbitMQConfig.RETRY_ROUTING_KEY,
                        jobId
                );

                System.out.println("Retry scheduled for job: " + jobId);
                System.out.println("Retry count: " + job.getRetryCount());

            } else {

                // Maximum attempts reached
                job.setStatus(JobStatus.FAILED);

                // Send permanently failed job to DLQ
                publishPersistentMessage(
                        RabbitMQConfig.DLQ_EXCHANGE,
                        RabbitMQConfig.DLQ_ROUTING_KEY,
                        jobId
                );

                System.out.println("Maximum retries reached for job: " + jobId);
                System.out.println("Job moved to DLQ: " + jobId);
            }

            jobRepository.save(job);

            System.out.println("Reason: " + error);
        }
    }
    private void publishPersistentMessage(
            String exchange,
            String routingKey,
            Long jobId) {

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
                }
        );
    }
}
