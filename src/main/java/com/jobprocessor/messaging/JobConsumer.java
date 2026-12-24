
package com.jobprocessor.messaging;

import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import com.jobprocessor.config.RabbitMQConfig;
import com.jobprocessor.entity.Job;
import com.jobprocessor.entity.JobStatus;
import com.jobprocessor.repository.JobRepository;

@Component
public class JobConsumer {

    private final JobRepository jobRepository;

    public JobConsumer(JobRepository jobRepository) {
        this.jobRepository = jobRepository;
    }

    @RabbitListener(queues = RabbitMQConfig.JOB_QUEUE)
    public void processJob(Long jobId) {

        System.out.println("Received job ID: " + jobId);

        // Step 1: Fetch job from PostgreSQL
        Job job = jobRepository.findById(jobId)
                .orElseThrow(() ->
                        new RuntimeException("Job not found: " + jobId));

        // Step 2: Mark job as PROCESSING
        job.setStatus(JobStatus.PROCESSING);
        job.setErrorMessage(null);
        jobRepository.save(job);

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

            // Step 5: Mark job as FAILED
            job.setStatus(JobStatus.FAILED);

            String error = e.getMessage();

            if (error == null || error.isBlank()) {
                error = e.getClass().getSimpleName();
            }

            job.setErrorMessage(error);
            jobRepository.save(job);

            System.out.println("Job failed: " + jobId);
            System.out.println("Reason: " + error);
        }
    }
}
