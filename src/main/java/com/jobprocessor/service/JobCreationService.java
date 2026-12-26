
package com.jobprocessor.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.jobprocessor.entity.Job;
import com.jobprocessor.entity.OutboxEvent;
import com.jobprocessor.repository.JobRepository;
import com.jobprocessor.repository.OutboxRepository;

@Service
public class JobCreationService {

    private final JobRepository jobRepository;
    private final OutboxRepository outboxRepository;

    public JobCreationService(
            JobRepository jobRepository,
            OutboxRepository outboxRepository) {
        this.jobRepository = jobRepository;
        this.outboxRepository = outboxRepository;
    }

    @Transactional
    public JobCreationResult createJob(Job job) {

        Job savedJob = jobRepository.saveAndFlush(job);

        OutboxEvent event = new OutboxEvent(
                savedJob.getId(),
                "JOB_CREATED"
        );

        outboxRepository.save(event);

        return new JobCreationResult(savedJob, true);
    }
}
