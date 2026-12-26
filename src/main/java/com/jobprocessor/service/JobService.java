package com.jobprocessor.service;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import com.jobprocessor.entity.Job;
import com.jobprocessor.entity.JobStatus;
import com.jobprocessor.exception.JobNotFoundException;
import com.jobprocessor.repository.JobRepository;


@Service
public class JobService {

    private final JobRepository jobRepository;
    private final JobCreationService jobCreationService;

    public JobService(
            JobRepository jobRepository,
            JobCreationService jobCreationService) {
        this.jobRepository = jobRepository;
        this.jobCreationService = jobCreationService;
    }

    public JobCreationResult createJob(Job job) {

        if (job.getIdempotencyKey() == null) {
            return jobCreationService.createJob(job);
        }

        try {
            return jobCreationService.createJob(job);

        } catch (DataIntegrityViolationException exception) {

            Job existingJob = jobRepository
                    .findByIdempotencyKey(job.getIdempotencyKey())
                    .orElseThrow(() -> exception);

            return new JobCreationResult(existingJob, false);
        }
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