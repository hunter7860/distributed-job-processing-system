package com.jobprocessor.service;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.jobprocessor.entity.Job;
import com.jobprocessor.entity.JobStatus;
import com.jobprocessor.entity.OutboxEvent;
import com.jobprocessor.exception.JobNotFoundException;
import com.jobprocessor.repository.JobRepository;
import com.jobprocessor.repository.OutboxRepository;

@Service
public class JobService {

    private final JobRepository jobRepository;
    private final OutboxRepository outboxRepository;

    public JobService(
            JobRepository jobRepository,
            OutboxRepository outboxRepository) {
        this.jobRepository = jobRepository;
        this.outboxRepository = outboxRepository;
    }

    @Transactional
    public Job createJob(Job job) {

        // Step 1: Save the job
        Job savedJob = jobRepository.save(job);

        // Step 2: Save an event in the Outbox
        OutboxEvent event = new OutboxEvent(
                savedJob.getId(),
                "JOB_CREATED"
        );

        outboxRepository.save(event);

        return savedJob;
    }

    public Job getJobById(Long id) {
        return jobRepository.findById(id)
                .orElseThrow(() -> new JobNotFoundException(id));
    }

    public Page<Job> getAllJobs(JobStatus status, Pageable pageable) {
        if (status == null) {
            return jobRepository.findAll(pageable);
        }

        return jobRepository.findByStatus(status, pageable);
    }
}