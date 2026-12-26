package com.jobprocessor.repository;

import java.time.LocalDateTime;
import java.util.List;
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
        SET j.status = com.jobprocessor.entity.JobStatus.PROCESSING,
            j.processingStartedAt = CURRENT_TIMESTAMP,
            j.executionToken = j.executionToken + 1
        WHERE j.id = :jobId
        AND j.status = com.jobprocessor.entity.JobStatus.PENDING
    """)
    int claimJob(@Param("jobId") Long jobId);

        @Modifying
@Transactional
@Query("""
    UPDATE Job j
    SET j.status = com.jobprocessor.entity.JobStatus.COMPLETED,
        j.errorMessage = null,
        j.processingStartedAt = null
    WHERE j.id = :jobId
    AND j.status = com.jobprocessor.entity.JobStatus.PROCESSING
    AND j.executionToken = :executionToken
""")
int completeJob(
        @Param("jobId") Long jobId,
        @Param("executionToken") Long executionToken
);


        @Modifying
        @Transactional
        @Query("""
            UPDATE Job j
            SET j.status = :status,
                j.retryCount = :retryCount,
                j.errorMessage = :errorMessage,
                j.processingStartedAt = null
            WHERE j.id = :jobId
            AND j.status = com.jobprocessor.entity.JobStatus.PROCESSING
            AND j.executionToken = :executionToken
        """)
        int updateFailedJob(
                @Param("jobId") Long jobId,
                @Param("executionToken") Long executionToken,
                @Param("status") JobStatus status,
                @Param("retryCount") Integer retryCount,
                @Param("errorMessage") String errorMessage
        );

        @Query(value = """
        SELECT *
        FROM jobs
        WHERE status = 'PROCESSING'
        AND processing_started_at < :cutoffTime
        ORDER BY processing_started_at
        LIMIT :batchSize
        FOR UPDATE SKIP LOCKED
        """, nativeQuery = true)
    List<Job> findStaleJobs(
            @Param("cutoffTime") LocalDateTime cutoffTime,
            @Param("batchSize") int batchSize
    );
        
    Optional<Job> findByIdempotencyKey(String idempotencyKey);
}