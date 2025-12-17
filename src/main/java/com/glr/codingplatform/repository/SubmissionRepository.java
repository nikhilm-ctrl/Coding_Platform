package com.glr.codingplatform.repository;

import com.glr.codingplatform.entity.Submission;
import com.glr.codingplatform.enums.SubmissionStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface SubmissionRepository extends JpaRepository<Submission, UUID> {

    Optional<Submission> findById(UUID id);

    Page<Submission> findByUserIdOrderByCreatedAtDesc(UUID userId, Pageable pageable);

    Page<Submission> findByProblemIdOrderByCreatedAtDesc(UUID problemId, Pageable pageable);

    @Query("SELECT s FROM Submission s WHERE s.userId = :userId AND s.problemId = :problemId " +
           "AND s.status = :status ORDER BY s.createdAt DESC")
    Page<Submission> findByUserIdAndProblemIdAndStatus(
            @Param("userId") UUID userId,
            @Param("problemId") UUID problemId,
            @Param("status") SubmissionStatus status,
            Pageable pageable
    );

    // Leaderboard aggregation query (all problems)
    @Query(value = """
        SELECT 
            s.user_id as userId,
            COUNT(*) as totalSubmissions,
            COUNT(CASE WHEN s.status = 'ACCEPTED' THEN 1 END) as acceptedCount,
            MIN(s.execution_time) as bestTime,
            MIN(s.memory_used) as bestMemory
        FROM submissions s
        WHERE s.status IN ('ACCEPTED', 'WRONG_ANSWER', 'TIME_LIMIT_EXCEEDED', 
                          'COMPILATION_ERROR', 'RUNTIME_ERROR', 'MEMORY_LIMIT_EXCEEDED')
        GROUP BY s.user_id
        """, nativeQuery = true)
    Page<Object[]> getLeaderboardData(Pageable pageable);
    
    // Leaderboard aggregation query (by problem)
    @Query(value = """
        SELECT 
            s.user_id as userId,
            COUNT(*) as totalSubmissions,
            COUNT(CASE WHEN s.status = 'ACCEPTED' THEN 1 END) as acceptedCount,
            MIN(s.execution_time) as bestTime,
            MIN(s.memory_used) as bestMemory
        FROM submissions s
        WHERE s.problem_id = :problemId
          AND s.status IN ('ACCEPTED', 'WRONG_ANSWER', 'TIME_LIMIT_EXCEEDED', 
                          'COMPILATION_ERROR', 'RUNTIME_ERROR', 'MEMORY_LIMIT_EXCEEDED')
        GROUP BY s.user_id
        """, nativeQuery = true)
    Page<Object[]> getLeaderboardDataByProblem(@Param("problemId") UUID problemId, Pageable pageable);

    // Count accepted submissions per user
    @Query("SELECT COUNT(DISTINCT s.problemId) FROM Submission s " +
           "WHERE s.userId = :userId AND s.status = :status")
    Long countAcceptedProblemsByUser(@Param("userId") UUID userId, @Param("status") SubmissionStatus status);
}

