package com.glr.codingplatform.controller;

import com.glr.codingplatform.dto.*;
import com.glr.codingplatform.enums.Difficulty;
import com.glr.codingplatform.service.ProblemService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@Slf4j
@RestController
@RequestMapping("/api/v1/problems")
@RequiredArgsConstructor
public class ProblemController {
    
    private final ProblemService problemService;
    
    @GetMapping("/health")
    public ResponseEntity<ApiResponse<String>> health() {
        return ResponseEntity.ok(ApiResponse.success("Problem Controller is working!", "Health check successful"));
    }
    
    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<ProblemDto>> getProblem(@PathVariable UUID id) {
        log.debug("GET /api/v1/problems/{}", id);
        ProblemDto problem = problemService.getProblemById(id);
        return ResponseEntity.ok(ApiResponse.success(problem));
    }
    
    @GetMapping
    public ResponseEntity<ApiResponse<ProblemListResponse>> getAllProblems(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "desc") String sortDir,
            @RequestParam(required = false) Difficulty difficulty,
            @RequestParam(required = false) String search) {
        
        log.debug("GET /api/v1/problems - page: {}, size: {}, sortBy: {}, sortDir: {}, difficulty: {}, search: {}", 
                page, size, sortBy, sortDir, difficulty, search);
        
        ProblemListResponse response = problemService.getAllProblems(
                page, size, sortBy, sortDir, difficulty, search);
        
        return ResponseEntity.ok(ApiResponse.success(response));
    }
    
    @PostMapping
    public ResponseEntity<ApiResponse<ProblemDto>> createProblem(
            @Valid @RequestBody CreateProblemRequest request) {
        
        log.debug("POST /api/v1/problems - title: {}", request.getTitle());
        ProblemDto createdProblem = problemService.createProblem(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(createdProblem, "Problem created successfully"));
    }
    
    @GetMapping("/languages")
    public ResponseEntity<ApiResponse<List<LanguageDto>>> getLanguages() {
        log.debug("GET /api/v1/problems/languages");
        List<LanguageDto> languages = problemService.getLanguages();
        return ResponseEntity.ok(ApiResponse.success(languages));
    }
}

