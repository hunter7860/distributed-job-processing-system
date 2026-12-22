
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

        // Step 2: Update status to PROCESSING
        job.setStatus(JobStatus.PROCESSING);
        jobRepository.save(job);

        System.out.println("Processing job: " + job.getTaskName());

        // Step 3: Simulate task execution
        System.out.println("Executing task...");

        // Step 4: Mark job as COMPLETED
        job.setStatus(JobStatus.COMPLETED);
        jobRepository.save(job);

        System.out.println("Job completed: " + jobId);
    }
}
