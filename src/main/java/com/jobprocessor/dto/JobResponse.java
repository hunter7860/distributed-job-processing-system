package com.jobprocessor.dto;
import java.time.LocalDateTime;

import com.jobprocessor.entity.Job;
import com.jobprocessor.entity.JobStatus;

public class JobResponse {

    private Long id;
    private String taskName;
    private String payload;
    private JobStatus status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private String errorMessage;
    private Integer retryCount;

    public JobResponse(Job job) {
        this.id = job.getId();
        this.taskName = job.getTaskName();
        this.payload = job.getPayload();
        this.status = job.getStatus();
        this.createdAt = job.getCreatedAt();
        this.updatedAt = job.getUpdatedAt();
        this.errorMessage = job.getErrorMessage();
        this.retryCount = job.getRetryCount();
        
    }

    public Long getId() {
        return id;
    }

    public String getTaskName() {
        return taskName;
    }

    public String getPayload() {
        return payload;
    }

    public JobStatus getStatus() {
        return status;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }
    public String getErrorMessage() {
        return errorMessage;
    }
    public Integer getRetryCount() {
        return retryCount;
    }
}