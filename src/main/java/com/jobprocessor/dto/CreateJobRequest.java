package com.jobprocessor.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class CreateJobRequest {

    @NotBlank(message = "Task name cannot be empty")
    @Size(max = 100, message = "Task name cannot exceed 100 characters")
    private String taskName;

    @NotBlank(message = "Payload cannot be empty")
    private String payload;

    public String getTaskName() {
        return taskName;
    }

    public void setTaskName(String taskName) {
        this.taskName = taskName;
    }

    public String getPayload() {
        return payload;
    }

    public void setPayload(String payload) {
        this.payload = payload;
    }
}