package com.glr.codingplatform.repository;

import com.glr.codingplatform.entity.TestCase;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface TestCaseRepository extends JpaRepository<TestCase, UUID> {

    /**
     * Find all test cases for a specific problem, ordered by order_index
     */
    List<TestCase> findByProblemIdOrderByOrderIndexAsc(UUID problemId);

    /**
     * Find test cases by problem ID and visibility (hidden/public)
     */
    List<TestCase> findByProblemIdAndIsHiddenOrderByOrderIndexAsc(UUID problemId, Boolean isHidden);

    /**
     * Delete all test cases for a specific problem
     */
    void deleteByProblemId(UUID problemId);

    /**
     * Count test cases for a problem
     */
    long countByProblemId(UUID problemId);
}
