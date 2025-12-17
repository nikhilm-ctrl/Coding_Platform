package com.glr.codingplatform.controller;

import com.glr.codingplatform.dto.ApiResponse;
import com.glr.codingplatform.dto.RunRequest;
import com.glr.codingplatform.dto.RunResponse;
import com.glr.codingplatform.service.RunService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@Slf4j
@RestController
@RequestMapping("/api/v1/runs")
@RequiredArgsConstructor
public class RunController {
    
    private final RunService runService;
    
    @PostMapping
    public ResponseEntity<ApiResponse<RunResponse>> submitRun(
            @Valid @RequestBody RunRequest   request) {
        log.debug("POST /api/v1/runs - languageId: {}", request.getLanguageId());
        RunResponse response = runService.submitRun(request);
        return ResponseEntity.ok(ApiResponse.success(response));
    }
    
    @GetMapping("/{token}")
    public ResponseEntity<ApiResponse<RunResponse>> getRunStatus(@PathVariable String token) {
        log.debug("GET /api/v1/runs/{} - Using first token to lookup batch tokens", token);
        // Token can be any token from the batch - service will lookup batch tokens from cache
        RunResponse response = runService.getRunStatus(token);
        return ResponseEntity.ok(ApiResponse.success(response));
    }
}

