
package com.jobprocessor.controller;

import java.util.List;

import org.junit.jupiter.api.Test;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jobprocessor.entity.Job;
import com.jobprocessor.entity.JobStatus;
import com.jobprocessor.service.JobCreationResult;
import com.jobprocessor.service.JobService;

@WebMvcTest(JobController.class)
class JobControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private JobService jobService;

    @Test
    void shouldCreateJobAndReturn201() throws Exception {

        Job job = new Job();
        job.setTaskName("SEND_EMAIL");
        job.setPayload("{\"email\":\"test@example.com\"}");
        job.setStatus(JobStatus.PENDING);
        
        when(jobService.createJob(any(Job.class)))
                .thenReturn(new JobCreationResult(job, true));

        mockMvc.perform(post("/api/v1/jobs")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                        "taskName": "SEND_EMAIL",
                        "payload": "{\\"email\\":\\"test@example.com\\"}"
                    }
                    """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.taskName").value("SEND_EMAIL"))
                .andExpect(jsonPath("$.status").value("PENDING"));
    }
    @Test
    void shouldReturn200WhenJobAlreadyExists() throws Exception {

        Job job = new Job();
        job.setTaskName("SEND_EMAIL");
        job.setPayload("{\"email\":\"test@example.com\"}");
        job.setStatus(JobStatus.PENDING);

        when(jobService.createJob(any(Job.class)))
                .thenReturn(new JobCreationResult(job, false));

        mockMvc.perform(post("/api/v1/jobs")
                .header("Idempotency-Key", "test-key-123")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                        "taskName": "SEND_EMAIL",
                        "payload": "{\\"email\\":\\"test@example.com\\"}"
                    }
                    """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.taskName").value("SEND_EMAIL"))
                .andExpect(jsonPath("$.status").value("PENDING"));
    }
    @Test
    void shouldReturnJobWhenIdExists() throws Exception {

        Long jobId = 101L;

        Job job = new Job();
        job.setTaskName("SEND_EMAIL");
        job.setPayload("{\"email\":\"test@example.com\"}");
        job.setStatus(JobStatus.COMPLETED);

        when(jobService.getJobById(jobId)).thenReturn(job);

        mockMvc.perform(
                org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .get("/api/v1/jobs/{id}", jobId)
        )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.taskName").value("SEND_EMAIL"))
                .andExpect(jsonPath("$.status").value("COMPLETED"));

        verify(jobService).getJobById(jobId);
    }

    @Test
    void shouldReturnAllJobsWithPagination() throws Exception {

        Job job1 = new Job();
        job1.setTaskName("SEND_EMAIL");
        job1.setPayload("{\"email\":\"first@example.com\"}");
        job1.setStatus(JobStatus.COMPLETED);

        Job job2 = new Job();
        job2.setTaskName("GENERATE_REPORT");
        job2.setPayload("{\"report\":\"monthly\"}");
        job2.setStatus(JobStatus.PENDING);

        PageImpl<Job> jobPage = new PageImpl<>(
                List.of(job1, job2),
                PageRequest.of(0, 10),
                2
        );

        when(jobService.getAllJobs(
                org.mockito.ArgumentMatchers.isNull(),
                any(org.springframework.data.domain.Pageable.class)
        )).thenReturn(jobPage);

        mockMvc.perform(
                org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .get("/api/v1/jobs")
                        .param("page", "0")
                        .param("size", "10")
        )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.content[0].taskName").value("SEND_EMAIL"))
                .andExpect(jsonPath("$.content[1].taskName").value("GENERATE_REPORT"))
                .andExpect(jsonPath("$.totalElements").value(2));
    }
    @Test
    void shouldFilterJobsByStatus() throws Exception {

        Job job = new Job();
        job.setTaskName("SEND_EMAIL");
        job.setPayload("{\"email\":\"test@example.com\"}");
        job.setStatus(JobStatus.COMPLETED);

        PageImpl<Job> jobPage = new PageImpl<>(
                List.of(job),
                PageRequest.of(0, 10),
                1
        );

        when(jobService.getAllJobs(
                org.mockito.ArgumentMatchers.eq(JobStatus.COMPLETED),
                any(org.springframework.data.domain.Pageable.class)
        )).thenReturn(jobPage);

        mockMvc.perform(
                org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .get("/api/v1/jobs")
                        .param("status", "COMPLETED")
        )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].status").value("COMPLETED"));
    }
    @Test
    void shouldReturn400WhenTaskNameIsMissing() throws Exception {

        mockMvc.perform(post("/api/v1/jobs")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                        "payload": "{\\"email\\":\\"test@example.com\\"}"
                    }
                    """))
                .andExpect(status().isBadRequest());
    }
}
