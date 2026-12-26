
package com.jobprocessor.controller;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.jobprocessor.dto.CreateJobRequest;
import com.jobprocessor.dto.JobResponse;
import com.jobprocessor.entity.Job;
import com.jobprocessor.entity.JobStatus;
import com.jobprocessor.service.JobCreationResult;
import com.jobprocessor.service.JobService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/jobs")
public class JobController {

    private final JobService jobService;
    
    public JobController(JobService jobService) {
        this.jobService = jobService;
        
    }

    // Create a new job
    @PostMapping
    public ResponseEntity<JobResponse> createJob(
            @Valid @RequestBody CreateJobRequest request,
            @RequestHeader(value = "Idempotency-Key", required = false)
            String idempotencyKey) {

        Job job = new Job();
        job.setTaskName(request.getTaskName());
        job.setPayload(request.getPayload());
        job.setIdempotencyKey(idempotencyKey);

        JobCreationResult result = jobService.createJob(job);

        HttpStatus status = result.created()
                ? HttpStatus.CREATED
                : HttpStatus.OK;

        return ResponseEntity
                .status(status)
                .body(new JobResponse(result.job()));
    }

    // Get job by ID
    @GetMapping("/{id}")
    public JobResponse getJobById(@PathVariable Long id) {
        return new JobResponse(jobService.getJobById(id));
    }

    // Get all jobs with pagination
    @GetMapping
    public Page<JobResponse> getAllJobs(
            @RequestParam(required = false) JobStatus status,
            Pageable pageable) {

        return jobService.getAllJobs(status, pageable)
                .map(JobResponse::new);
    }
    
}
