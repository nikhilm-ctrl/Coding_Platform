package com.glr.codingplatform.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.glr.codingplatform.dto.RunRequest;
import com.glr.codingplatform.dto.RunResponse;
import com.glr.codingplatform.enums.RunStatus;
import com.glr.codingplatform.exception.BusinessException;
import com.glr.codingplatform.exception.ResourceNotFoundException;
import com.glr.codingplatform.repository.ProblemRepository;
import com.glr.codingplatform.service.Judge0Client.Judge0QueueFullException;
import com.glr.codingplatform.service.Judge0Client.Judge0SubmissionRequest;
import com.glr.codingplatform.service.Judge0Client.Judge0SubmissionResponse;
import com.glr.codingplatform.service.Judge0Client.Judge0SubmissionResult;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Slf4j
@Service
@RequiredArgsConstructor
public class RunService {
    
    private final Judge0Client judge0Client;
    private final ProblemRepository problemRepository;
    private final ObjectMapper objectMapper;
    
    // In-memory cache for run data (token -> RunData with expiration)
    private final Map<String, RunDataWithExpiry> runCache = new ConcurrentHashMap<>();
    private static final Duration CACHE_TTL = Duration.ofMinutes(30);
    
    /**
     * Submit a run request to Judge0 with multiple test cases
     * Creates batch submission (one per test case) and returns immediately with tokens
     */
    public RunResponse submitRun(RunRequest request) {
        log.debug("Submitting run request - languageId: {}, testCases: {}", 
                request.getLanguageId(), request.getTestCases().size());
        
        // Validation
        validateRunRequest(request);
        
        // Prepare batch submission requests (one per test case)
        List<Judge0SubmissionRequest> batchRequests = request.getTestCases().stream()
                .map(testCase -> Judge0SubmissionRequest.builder()
                        .sourceCode(request.getCode())
                        .languageId(request.getLanguageId())
                        .stdin(testCase.getInput())
                        .expectedOutput(testCase.getExpectedOutput())
                        .build())
                .toList();
        
        try {
            // Submit to Judge0 batch API
            List<Judge0SubmissionResponse> responses = judge0Client.submitBatch(batchRequests);
            
            if (responses.isEmpty()) {
                throw new BusinessException("Failed to get tokens from Judge0", "JUDGE0_ERROR");
            }
            
            // Extract tokens from responses
            List<String> tokens = responses.stream()
                    .map(r -> r.getToken())
                    .filter(token -> token != null && !token.isEmpty())
                    .toList();
            
            if (tokens.isEmpty()) {
                throw new BusinessException("No valid tokens returned from Judge0", "JUDGE0_ERROR");
            }
            
            // Store all tokens as comma-separated string
            String allTokens = String.join(",", tokens);
            String primaryToken = tokens.get(0); // Use first token as cache key
            
            // Store in memory cache (use first token as key for lookup)
            RunData runData = RunData.builder()
                    .token(primaryToken) // Used as cache key only
                    .batchTokens(allTokens) // All tokens for batch polling
                    .code(request.getCode())
                    .languageId(request.getLanguageId())
                    .status(RunStatus.IN_QUEUE)
                    .createdAt(LocalDateTime.now())
                    .build();
            
            storeRunData(primaryToken, runData);
            
            log.info("Run submitted successfully, tokens: {}", allTokens);
            
            return RunResponse.builder()
                    .batchTokens(allTokens)
                    .status(RunStatus.IN_QUEUE)
                    .message("Execution started with " + tokens.size() + " test case(s), use GET /api/v1/runs/{firstToken} to poll results")
                    .build();
                    
        } catch (Judge0QueueFullException e) {
            log.warn("Judge0 queue is full");
            return RunResponse.builder()
                    .status(RunStatus.QUEUE_FULL)
                    .message("Judge0 queue is currently full. Please try again later.")
                    .build();
        } catch (Exception e) {
            log.error("Error submitting run to Judge0", e);
            throw new BusinessException("Failed to submit run: " + e.getMessage(), "JUDGE0_ERROR");
        }
    }
    
    /**
     * Get run status by token (first token from batch)
     * Always polls Judge0 batch API to get latest status
     */
    public RunResponse getRunStatus(String token) {
        log.debug("Getting run status for token: {}", token);
        
        // Get from cache to retrieve batch tokens
        RunData runData = getRunData(token);
        if (runData == null) {
            throw new ResourceNotFoundException("Run", token);
        }
        
        // Always poll Judge0 batch API to get latest status (don't trust cache status)
        try {
            String batchTokens = runData.getBatchTokens();
            if (batchTokens == null || batchTokens.isEmpty()) {
                // Fallback to single token polling
                batchTokens = token;
            }
            
            log.debug("Polling Judge0 batch API with tokens: {}", batchTokens);
            List<Judge0SubmissionResult> results = judge0Client.getBatchSubmissions(batchTokens);
            
            if (results == null || results.isEmpty()) {
                log.warn("No results returned from Judge0 for tokens: {}", batchTokens);
                // Return cached data if available
                return buildRunResponse(runData);
            }
            
            log.debug("Received {} results from Judge0", results.size());
            
            // Log all statuses for debugging
            for (int i = 0; i < results.size(); i++) {
                Judge0SubmissionResult r = results.get(i);
                if (r.getStatus() != null && r.getStatus().getId() != null) {
                    log.debug("Test case {} status: {} (id: {})", i, r.getStatus().getDescription(), r.getStatus().getId());
                } else {
                    log.debug("Test case {} status: null", i);
                }
            }
            
            // Check if all submissions are complete
            boolean allComplete = results.stream()
                    .allMatch(r -> {
                        if (r.getStatus() == null || r.getStatus().getId() == null) {
                            return false;
                        }
                        Integer statusId = r.getStatus().getId();
                        return isFinalStatus(statusId);
                    });
            
            log.debug("All test cases complete: {}", allComplete);
            
            // Determine overall status based on all results
            RunStatus overallStatus = determineOverallStatus(results);
            log.debug("Determined overall status: {}", overallStatus);
            
            // Update run data with latest results from Judge0
            // Use overallStatus (ACCEPTED, WRONG_ANSWER, etc.) not COMPLETED
            runData.setStatus(overallStatus);
            runData.setSubmissions(results); // Store results as list
            
            // Always update cache with latest status from Judge0
            storeRunData(token, runData);
            
            return buildRunResponse(runData);
            
        } catch (Exception e) {
            log.error("Error polling Judge0 for token: {}", token, e);
            // Return cached data if polling fails
            return buildRunResponse(runData);
        }
    }
    
    /**
     * Determine overall status from batch results
     * Priority: Error > Wrong Answer > Accepted > Processing > In Queue
     */
    private RunStatus determineOverallStatus(List<Judge0SubmissionResult> results) {
        if (results == null || results.isEmpty()) {
            return RunStatus.IN_QUEUE;
        }
        
        RunStatus overallStatus = null;
        boolean hasProcessing = false;
        boolean hasInQueue = false;
        
        for (Judge0SubmissionResult result : results) {
            if (result.getStatus() == null || result.getStatus().getId() == null) {
                hasInQueue = true;
                continue;
            }
            
            Integer statusId = result.getStatus().getId();
            RunStatus currentStatus = mapJudge0StatusToRunStatus(statusId);
            
            log.debug("Processing result with statusId: {}, mapped to: {}", statusId, currentStatus);
            
            // Track processing states (only if not final)
            if (!isFinalStatus(statusId)) {
                if (currentStatus == RunStatus.PROCESSING) {
                    hasProcessing = true;
                } else if (currentStatus == RunStatus.IN_QUEUE) {
                    hasInQueue = true;
                }
                // If any are still processing, we can't determine final status yet
                continue;
            }
            
            // Priority 1: Return first error found immediately
            if (currentStatus == RunStatus.COMPILATION_ERROR || 
                currentStatus == RunStatus.RUNTIME_ERROR ||
                currentStatus == RunStatus.TIME_LIMIT_EXCEEDED ||
                currentStatus == RunStatus.MEMORY_LIMIT_EXCEEDED) {
                log.debug("Found error status: {}", currentStatus);
                return currentStatus;
            }
            
            // Priority 2: Wrong Answer (if not already found an error)
            if (currentStatus == RunStatus.WRONG_ANSWER) {
                if (overallStatus == null || overallStatus == RunStatus.ACCEPTED) {
                    overallStatus = RunStatus.WRONG_ANSWER;
                }
            }
            // Priority 3: Accepted (only if no wrong answer found)
            else if (currentStatus == RunStatus.ACCEPTED) {
                if (overallStatus == null || overallStatus == RunStatus.ACCEPTED) {
                    overallStatus = RunStatus.ACCEPTED;
                }
            }
        }
        
        // If we have processing or in-queue states, return that (not all are final)
        if (hasProcessing) {
            return RunStatus.PROCESSING;
        }
        if (hasInQueue) {
            return RunStatus.IN_QUEUE;
        }
        
        // Return determined status or default to ACCEPTED if all passed
        return overallStatus != null ? overallStatus : RunStatus.ACCEPTED;
    }
    
    private void validateRunRequest(RunRequest request) {
        if (request.getCode() == null || request.getCode().isBlank()) {
            throw new BusinessException("Code is required", "INVALID_REQUEST");
        }
        
        if (request.getLanguageId() == null) {
            throw new BusinessException("Language ID is required", "INVALID_REQUEST");
        }
        
        if (request.getTestCases() == null || request.getTestCases().isEmpty()) {
            throw new BusinessException("At least one test case is required", "INVALID_REQUEST");
        }
    }
    
    private RunStatus mapJudge0StatusToRunStatus(Integer statusId) {
        if (statusId == null) {
            return RunStatus.IN_QUEUE;
        }
        
        return switch (statusId) {
            case 1 -> RunStatus.IN_QUEUE;
            case 2 -> RunStatus.PROCESSING;
            case 3 -> RunStatus.ACCEPTED;
            case 4 -> RunStatus.WRONG_ANSWER;
            case 5 -> RunStatus.TIME_LIMIT_EXCEEDED;
            case 6 -> RunStatus.COMPILATION_ERROR;
            case 7 -> RunStatus.RUNTIME_ERROR;
            case 8 -> RunStatus.RUNTIME_ERROR;
            case 9 -> RunStatus.RUNTIME_ERROR;
            case 10 -> RunStatus.RUNTIME_ERROR;
            case 11 -> RunStatus.RUNTIME_ERROR;
            case 12 -> RunStatus.MEMORY_LIMIT_EXCEEDED;
            default -> RunStatus.PROCESSING;
        };
    }
    
    private boolean isFinalStatus(Integer statusId) {
        // Status 1 and 2 are not final (In Queue, Processing)
        // Status 3-11 are final
        return statusId != null && statusId >= 3;
    }
    
    private void storeRunData(String token, RunData runData) {
        LocalDateTime expiryTime = LocalDateTime.now().plus(CACHE_TTL);
        runCache.put(token, new RunDataWithExpiry(runData, expiryTime));
        log.debug("Stored run data in memory cache for token: {}", token);
    }
    
    private RunData getRunData(String token) {
        RunDataWithExpiry dataWithExpiry = runCache.get(token);
        if (dataWithExpiry == null) {
            return null;
        }
        
        // Check if expired
        if (LocalDateTime.now().isAfter(dataWithExpiry.getExpiryTime())) {
            runCache.remove(token);
            log.debug("Removed expired run data for token: {}", token);
            return null;
        }
        
        return dataWithExpiry.getRunData();
    }
    
    /**
     * Scheduled task to clean up expired run data
     * Runs every 5 minutes
     */
    @Scheduled(fixedRate = 300000) // 5 minutes
    public void cleanupExpiredRuns() {
        log.debug("Cleaning up expired run data");
        LocalDateTime now = LocalDateTime.now();
        runCache.entrySet().removeIf(entry -> 
            now.isAfter(entry.getValue().getExpiryTime())
        );
    }
    
    private RunResponse buildRunResponse(RunData runData) {
        // Convert Judge0SubmissionResult to RunResponse.SubmissionResult
        List<RunResponse.SubmissionResult> submissions = null;
        if (runData.getSubmissions() != null && !runData.getSubmissions().isEmpty()) {
            submissions = runData.getSubmissions().stream()
                    .map(result -> {
                        RunResponse.StatusInfo statusInfo = null;
                        if (result.getStatus() != null) {
                            statusInfo = RunResponse.StatusInfo.builder()
                                    .id(result.getStatus().getId())
                                    .description(result.getStatus().getDescription())
                                    .build();
                        }
                        return RunResponse.SubmissionResult.builder()
                                .token(result.getToken())
                                .status(statusInfo)
                                .stdout(result.getStdout())
                                .stderr(result.getStderr())
                                .compileOutput(result.getCompileOutput())
                                .time(result.getTime())
                                .memory(result.getMemory())
                                .build();
                    })
                    .toList();
        }
        
        return RunResponse.builder()
                .batchTokens(runData.getBatchTokens())
                .submissions(submissions)
                .status(runData.getStatus())
                .message(getStatusMessage(runData.getStatus()))
                .build();
    }
    
    private String getStatusMessage(RunStatus status) {
        return switch (status) {
            case IN_QUEUE -> "Execution is in queue, waiting to be processed";
            case PROCESSING -> "Execution is in progress";
            case ACCEPTED -> "All test cases passed successfully";
            case WRONG_ANSWER -> "One or more test cases failed (wrong output)";
            case COMPILATION_ERROR -> "Code compilation failed";
            case RUNTIME_ERROR -> "Runtime error occurred during execution";
            case TIME_LIMIT_EXCEEDED -> "Execution exceeded time limit";
            case MEMORY_LIMIT_EXCEEDED -> "Execution exceeded memory limit";
            case COMPLETED -> "All test cases completed";
            case QUEUE_FULL -> "Judge0 queue is full, please try again later";
            case NOT_FOUND -> "Run not found or expired";
            default -> "Execution status: " + status;
        };
    }
    
    @Data
    @lombok.Builder
    @NoArgsConstructor
    @AllArgsConstructor
    private static class RunData {
        private String token; // Primary token for API compatibility
        private String batchTokens; // Comma-separated tokens for batch polling
        private String code;
        private Integer languageId;
        private RunStatus status;
        private List<Judge0SubmissionResult> submissions; // Store results as list
        private LocalDateTime createdAt;
    }
    
    @Data
    @AllArgsConstructor
    private static class RunDataWithExpiry {
        private RunData runData;
        private LocalDateTime expiryTime;
    }
}

