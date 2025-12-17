package com.glr.codingplatform.controller;

import com.glr.codingplatform.dto.ApiResponse;
import com.glr.codingplatform.dto.SubmitRequest;
import com.glr.codingplatform.dto.SubmitResponse;
import com.glr.codingplatform.dto.SubmissionResponse;
import com.glr.codingplatform.service.SubmitService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@Slf4j
@RestController
@RequestMapping("/api/v1/submissions")
@RequiredArgsConstructor
public class SubmitController {
    
    private final SubmitService submitService;
    
    @PostMapping
    public ResponseEntity<ApiResponse<SubmitResponse>> submitSolution(
            @Valid @RequestBody SubmitRequest request) {
        log.debug("POST /api/v1/submissions - problemId: {}, userId: {}", 
                request.getProblemId(), request.getUserId());
        SubmitResponse response = submitService.submitSolution(request);
        return ResponseEntity.ok(ApiResponse.success(response));
    }
    
    @GetMapping("/{submissionId}")
    public ResponseEntity<ApiResponse<SubmissionResponse>> getSubmission(
            @PathVariable UUID submissionId) {
        log.debug("GET /api/v1/submissions/{}", submissionId);
        SubmissionResponse response = submitService.getSubmission(submissionId);
        return ResponseEntity.ok(ApiResponse.success(response));
    }
}

