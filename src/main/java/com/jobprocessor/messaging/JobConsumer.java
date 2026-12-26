
package com.jobprocessor.messaging;

import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

import com.jobprocessor.config.RabbitMQConfig;
import com.jobprocessor.entity.Job;
import com.jobprocessor.entity.JobStatus;
import com.jobprocessor.repository.JobRepository;
import com.jobprocessor.service.JobClaimService;

@Component
public class JobConsumer {

    private final JobRepository jobRepository;
    private final RabbitTemplate rabbitTemplate;
    private final JobClaimService jobClaimService;

    private static final int MAX_RETRIES = 3;

    public JobConsumer(
            JobRepository jobRepository,
            RabbitTemplate rabbitTemplate,
            JobClaimService jobClaimService) {

        this.jobRepository = jobRepository;
        this.rabbitTemplate = rabbitTemplate;
        this.jobClaimService = jobClaimService;
    }

    @RabbitListener(queues = RabbitMQConfig.JOB_QUEUE)
    public void processJob(Long jobId) {

        System.out.println("Received job ID: " + jobId);

        // Step 1: Atomically claim the job and retrieve its token
        var token = jobClaimService.claimJob(jobId);

        if (token.isEmpty()) {
            System.out.println("Job cannot be claimed: " + jobId);
            return;
        }

        Long executionToken = token.get();

        // Step 2: Fetch job details
        Job job = jobRepository.findById(jobId).orElse(null);

        if (job == null) {
            System.err.println("Job disappeared after claiming: " + jobId);
            return;
        }

        System.out.println(
                "Processing job: " + job.getTaskName()
                        + ", execution token: " + executionToken
        );

        try {
            // Step 3: Execute task
            System.out.println("Executing task...");

            if ("FAIL_TEST".equals(job.getTaskName())) {
                throw new IllegalStateException(
                        "Simulated processing failure"
                );
            }

            // Actual task execution will go here.

            // Step 4: Complete only if this worker still owns the job
            int completedRows =
                    jobRepository.completeJob(jobId, executionToken);

            if (completedRows == 0) {
                System.out.println(
                        "Stale worker cannot complete job: " + jobId
                );
                return;
            }

            System.out.println("Job completed: " + jobId);

        } catch (Exception e) {

            // Step 5: Prepare failure details
            int retryCount =
                    (job.getRetryCount() == null
                            ? 0 : job.getRetryCount()) + 1;

            String error = e.getMessage();

            if (error == null || error.isBlank()) {
                error = e.getClass().getSimpleName();
            }

            JobStatus newStatus =
                    retryCount < MAX_RETRIES
                            ? JobStatus.PENDING
                            : JobStatus.FAILED;

            // Step 6: Update only if this worker still owns the job
            int updated = jobRepository.updateFailedJob(
                    jobId,
                    executionToken,
                    newStatus,
                    retryCount,
                    error
            );

            if (updated == 0) {
                System.out.println(
                        "Stale worker cannot update failed job: " + jobId
                );
                return;
            }

            // Step 7: Publish retry or DLQ message
            if (newStatus == JobStatus.PENDING) {

                publishPersistentMessage(
                        RabbitMQConfig.RETRY_EXCHANGE,
                        RabbitMQConfig.RETRY_ROUTING_KEY,
                        jobId
                );

                System.out.println("Retry scheduled for job: " + jobId);

            } else {

                publishPersistentMessage(
                        RabbitMQConfig.DLQ_EXCHANGE,
                        RabbitMQConfig.DLQ_ROUTING_KEY,
                        jobId
                );

                System.out.println("Job moved to DLQ: " + jobId);
            }

            System.out.println("Retry count: " + retryCount);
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
