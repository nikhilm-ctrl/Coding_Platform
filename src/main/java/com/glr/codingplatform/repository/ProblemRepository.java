package com.glr.codingplatform.repository;

import com.glr.codingplatform.entity.Problem;
import com.glr.codingplatform.enums.Difficulty;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface ProblemRepository extends JpaRepository<Problem, UUID> {

    Optional<Problem> findByIdAndIsActiveTrue(UUID id);

    Page<Problem> findAllByIsActiveTrue(Pageable pageable);

    @Query(value = "SELECT * FROM problems p WHERE p.is_active = true " +
           "AND (CAST(:difficulty AS VARCHAR) IS NULL OR p.difficulty = CAST(:difficulty AS VARCHAR)) " +
           "AND (CAST(:searchTerm AS VARCHAR) IS NULL OR LOWER(p.title) LIKE LOWER('%' || CAST(:searchTerm AS VARCHAR) || '%')) " +
           "ORDER BY p.created_at DESC",
           nativeQuery = true,
           countQuery = "SELECT COUNT(*) FROM problems p WHERE p.is_active = true " +
           "AND (CAST(:difficulty AS VARCHAR) IS NULL OR p.difficulty = CAST(:difficulty AS VARCHAR)) " +
           "AND (CAST(:searchTerm AS VARCHAR) IS NULL OR LOWER(p.title) LIKE LOWER('%' || CAST(:searchTerm AS VARCHAR) || '%'))")
    Page<Problem> findActiveProblemsWithFilters(
            @Param("difficulty") String difficulty,
            @Param("searchTerm") String searchTerm,
            org.springframework.data.domain.Pageable pageable
    );

    @Query("SELECT COUNT(p) > 0 FROM Problem p WHERE LOWER(p.title) = LOWER(:title)")
    boolean existsByTitleIgnoreCase(@Param("title") String title);
}

