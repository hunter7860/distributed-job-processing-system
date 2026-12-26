
package com.jobprocessor.service;

import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.jobprocessor.entity.Job;
import com.jobprocessor.repository.JobRepository;

@Service
public class JobClaimService {

    private final JobRepository jobRepository;

    public JobClaimService(JobRepository jobRepository) {
        this.jobRepository = jobRepository;
    }

    @Transactional
    public Optional<Long> claimJob(Long jobId) {

        int updatedRows = jobRepository.claimJob(jobId);

        if (updatedRows == 0) {
            return Optional.empty();
        }

        Job job = jobRepository.findById(jobId).orElse(null);

        if (job == null) {
            return Optional.empty();
        }

        return Optional.of(job.getExecutionToken());
    }
}
