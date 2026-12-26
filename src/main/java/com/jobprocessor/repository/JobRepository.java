package com.jobprocessor.repository;

import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import com.jobprocessor.entity.Job;
import com.jobprocessor.entity.JobStatus;

public interface JobRepository extends JpaRepository<Job, Long> {

    Page<Job> findByStatus(JobStatus status, Pageable pageable);

    @Modifying
    @Transactional
    @Query("""
        UPDATE Job j
        SET j.status = com.jobprocessor.entity.JobStatus.PROCESSING
        WHERE j.id = :jobId
        AND j.status = com.jobprocessor.entity.JobStatus.PENDING
    """)
    int claimJob(@Param("jobId") Long jobId);
    
    Optional<Job> findByIdempotencyKey(String idempotencyKey);
}