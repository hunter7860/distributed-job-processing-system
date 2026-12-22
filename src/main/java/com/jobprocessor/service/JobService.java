
package com.jobprocessor.service;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import com.jobprocessor.entity.Job;
import com.jobprocessor.entity.JobStatus;
import com.jobprocessor.exception.JobNotFoundException;
import com.jobprocessor.messaging.JobProducer;
import com.jobprocessor.repository.JobRepository;



@Service
public class JobService {

    
    private final JobProducer jobProducer;
    private final JobRepository jobRepository;

    public JobService(JobRepository jobRepository, JobProducer jobProducer) {
        this.jobRepository = jobRepository;
        this.jobProducer = jobProducer;
    }

    public Job createJob(Job job) {

        // Step 1: Save job in PostgreSQL
        Job savedJob = jobRepository.save(job);

        // Step 2: Publish job ID to RabbitMQ
        jobProducer.publishJob(savedJob.getId());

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
