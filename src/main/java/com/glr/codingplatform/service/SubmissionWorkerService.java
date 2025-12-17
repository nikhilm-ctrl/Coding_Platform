package com.glr.codingplatform.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.glr.codingplatform.dto.SqsSubmissionMessage;
import com.glr.codingplatform.dto.TestCaseDto;
import com.glr.codingplatform.entity.Submission;
import com.glr.codingplatform.enums.SubmissionStatus;
import com.glr.codingplatform.enums.Verdict;
import com.glr.codingplatform.repository.SubmissionRepository;
import com.glr.codingplatform.service.Judge0Client.Judge0QueueFullException;
import com.glr.codingplatform.service.Judge0Client.Judge0SubmissionRequest;
import com.glr.codingplatform.service.Judge0Client.Judge0SubmissionResult;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Worker service that processes submissions from SQS queue
 * This service handles Judge0 communication and result processing
 * Called by SqsListenerService when messages are received from SQS
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SubmissionWorkerService {
    
    private final Judge0Client judge0Client;
    private final SubmissionRepository submissionRepository;
    private final ObjectMapper objectMapper;
    
    // Retry configuration (can be moved to application.yml if needed)
    private static final int MAX_RETRIES = 5;
    private static final long INITIAL_DELAY_MS = 2000L; // 2 seconds
    private static final int MULTIPLIER = 2;
    private static final long MAX_DELAY_MS = 32000L; // 32 seconds
    
    /**
     * Process submission message from SQS
     * This method is called by the SQS listener
     */
    @Async
    @Transactional
    public CompletableFuture<Void> processSubmission(SqsSubmissionMessage message) {
        UUID submissionId = message.getSubmissionId();
        log.info("Processing submission: {}", submissionId);
        
        try {
            // Retry logic to handle race condition where submission might not be committed yet
            Submission submission = null;
            int maxRetries = 5;
            int retryCount = 0;
            long retryDelayMs = 100; // Start with 100ms delay
            
            while (submission == null && retryCount < maxRetries) {
                submission = submissionRepository.findById(submissionId).orElse(null);
                
                if (submission == null) {
                    retryCount++;
                    if (retryCount < maxRetries) {
                        log.debug("Submission {} not found, retrying ({}/{})...", submissionId, retryCount, maxRetries);
                        try {
                            Thread.sleep(retryDelayMs);
                            retryDelayMs *= 2; // Exponential backoff
                        } catch (InterruptedException e) {
                            Thread.currentThread().interrupt();
                            log.error("Interrupted while waiting for submission", e);
                            return CompletableFuture.completedFuture(null);
                        }
                    }
                }
            }
            
            if (submission == null) {
                log.error("Submission {} not found after {} retries", submissionId, maxRetries);
                return CompletableFuture.completedFuture(null);
            }
            
            if (submission.getStatus() != SubmissionStatus.PENDING) {
                log.warn("Submission {} is not in PENDING status, current status: {}", 
                        submissionId, submission.getStatus());
                return CompletableFuture.completedFuture(null);
            }
            
            // Prepare batch submission requests for all test cases
            List<Judge0SubmissionRequest> batchRequests = new ArrayList<>();
            for (TestCaseDto testCase : message.getTestCases()) {
                Judge0SubmissionRequest request = Judge0SubmissionRequest.builder()
                        .sourceCode(message.getCode())
                        .languageId(message.getLanguageId())
                        .stdin(testCase.getInput())
                        .expectedOutput(testCase.getExpectedOutput())
                        .build();
                batchRequests.add(request);
            }
            
            // Submit to Judge0 with exponential backoff retry
            List<String> tokens = submitToJudge0WithRetry(batchRequests, submissionId);
            
            if (tokens.isEmpty()) {
                // All retries failed
                updateSubmissionStatus(submissionId, SubmissionStatus.JUDGE_ERROR, 
                        null, null, null, Verdict.FAILED, "Failed to submit to Judge0 after retries");
                return CompletableFuture.completedFuture(null);
            }
            
            // Update submission with tokens and status
            String tokenString = String.join(",", tokens);
            submission.setToken(tokenString);
            submission.setStatus(SubmissionStatus.PROCESSING);
            submissionRepository.save(submission);
            log.info("Updated submission {} with tokens, status: PROCESSING", submissionId);
            
            // Poll Judge0 for results asynchronously
            pollJudge0ForResults(submissionId, tokens, message.getTestCases());
            
        } catch (Exception e) {
            log.error("Error processing submission: {}", submissionId, e);
            updateSubmissionStatus(submissionId, SubmissionStatus.JUDGE_ERROR, 
                    null, null, null, Verdict.FAILED, "Error processing submission: " + e.getMessage());
        }
        
        return CompletableFuture.completedFuture(null);
    }
    
    /**
     * Submit to Judge0 with exponential backoff retry
     */
    private List<String> submitToJudge0WithRetry(List<Judge0SubmissionRequest> requests, UUID submissionId) {
        long currentDelay = INITIAL_DELAY_MS;
        
        for (int attempt = 1; attempt <= MAX_RETRIES; attempt++) {
            try {
                log.debug("Submitting to Judge0, attempt {}/{}", attempt, MAX_RETRIES);
                var responses = judge0Client.submitBatch(requests);
                
                List<String> tokens = responses.stream()
                        .map(r -> r.getToken())
                        .filter(t -> t != null)
                        .toList();
                
                if (!tokens.isEmpty()) {
                    log.info("Successfully submitted to Judge0, got {} tokens", tokens.size());
                    return tokens;
                }
                
            } catch (Judge0QueueFullException e) {
                log.warn("Judge0 queue full, attempt {}/{}", attempt, MAX_RETRIES);
                if (attempt < MAX_RETRIES) {
                    try {
                        Thread.sleep(currentDelay);
                        currentDelay = Math.min(currentDelay * MULTIPLIER, MAX_DELAY_MS);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        log.error("Interrupted during backoff", ie);
                        break;
                    }
                } else {
                    log.error("Max retries reached for submission: {}", submissionId);
                }
            } catch (Exception e) {
                log.error("Error submitting to Judge0, attempt {}/{}", attempt, MAX_RETRIES, e);
                if (attempt < MAX_RETRIES) {
                    try {
                        Thread.sleep(currentDelay);
                        currentDelay = Math.min(currentDelay * MULTIPLIER, MAX_DELAY_MS);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        log.error("Interrupted during backoff", ie);
                        break;
                    }
                }
            }
        }
        
        return List.of();
    }
    
    /**
     * Poll Judge0 for results and update submission (public method for SubmitService)
     */
    @Async
    public void pollAndUpdateSubmission(UUID submissionId, List<String> tokens, List<TestCaseDto> testCases) {
        pollJudge0ForResults(submissionId, tokens, testCases);
    }
    
    /**
     * Poll Judge0 for results until all test cases are complete
     */
    @Async
    private void pollJudge0ForResults(UUID submissionId, List<String> tokens, List<TestCaseDto> testCases) {
        log.info("Starting to poll Judge0 for submission: {}, tokens: {}", submissionId, tokens.size());
        
        boolean allComplete = false;
        int maxPollAttempts = 300; // Max 10 minutes (300 * 2 seconds)
        int pollAttempt = 0;
        
        while (!allComplete && pollAttempt < maxPollAttempts) {
            try {
                // Poll all tokens
                String tokenString = String.join(",", tokens);
                List<Judge0SubmissionResult> results = judge0Client.getBatchSubmissions(tokenString);
                
                if (results.size() != tokens.size()) {
                    log.warn("Mismatch in result count for submission: {}", submissionId);
                    pollAttempt++;
                    Thread.sleep(2000); // Wait 2 seconds before next poll
                    continue;
                }
                
                // Check if all are complete (status >= 3)
                allComplete = results.stream()
                        .allMatch(r -> r.getStatus() != null && r.getStatus().getId() >= 3);
                
                if (allComplete) {
                    // Process results
                    processResults(submissionId, results, testCases);
                    break;
                }
                
                pollAttempt++;
                Thread.sleep(2000); // Wait 2 seconds before next poll
                
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                log.error("Interrupted while polling Judge0 for submission: {}", submissionId);
                break;
            } catch (Exception e) {
                log.error("Error polling Judge0 for submission: {}", submissionId, e);
                pollAttempt++;
                try {
                    Thread.sleep(2000);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }
        
        if (!allComplete) {
            log.error("Polling timeout for submission: {}", submissionId);
            updateSubmissionStatus(submissionId, SubmissionStatus.JUDGE_ERROR, 
                    null, null, null, Verdict.FAILED, "Polling timeout");
        }
    }
    
    /**
     * Process final results from Judge0
     */
    @Transactional
    public void processResults(UUID submissionId, List<Judge0SubmissionResult> results, List<TestCaseDto> testCases) {
        log.info("Processing results for submission: {}", submissionId);
        
        Submission submission = submissionRepository.findById(submissionId)
                .orElseThrow(() -> new RuntimeException("Submission not found: " + submissionId));
        
        int totalTestCases = results.size();
        int passedTestCases = 0;
        BigDecimal maxExecutionTime = BigDecimal.ZERO;
        Long maxMemoryUsed = 0L;
        List<TestResult> testResults = new ArrayList<>();
        
        for (int i = 0; i < results.size(); i++) {
            Judge0SubmissionResult result = results.get(i);
            Integer statusId = result.getStatus() != null ? result.getStatus().getId() : 0;
            
            boolean passed = statusId == 3; // 3 = Accepted
            if (passed) {
                passedTestCases++;
            }
            
            // Track max execution time and memory
            if (result.getTime() != null && !result.getTime().isEmpty()) {
                try {
                    BigDecimal time = new BigDecimal(result.getTime());
                    if (time.compareTo(maxExecutionTime) > 0) {
                        maxExecutionTime = time;
                    }
                } catch (NumberFormatException e) {
                    log.warn("Invalid time format: {}", result.getTime());
                }
            }
            
            if (result.getMemory() != null && result.getMemory() > maxMemoryUsed) {
                maxMemoryUsed = result.getMemory();
            }
            
            // Build test result
            TestResult testResult = TestResult.builder()
                    .testCaseIndex(i)
                    .statusId(statusId)
                    .statusDescription(result.getStatus() != null ? result.getStatus().getDescription() : "Unknown")
                    .passed(passed)
                    .stdout(result.getStdout())
                    .stderr(result.getStderr())
                    .compileOutput(result.getCompileOutput())
                    .time(result.getTime())
                    .memory(result.getMemory())
                    .build();
            testResults.add(testResult);
        }
        
        // Determine final status and verdict
        SubmissionStatus finalStatus;
        Verdict verdict;
        
        if (passedTestCases == totalTestCases) {
            finalStatus = SubmissionStatus.ACCEPTED;
            verdict = Verdict.PASSED;
        } else {
            // Determine the first failure reason
            Judge0SubmissionResult firstFailure = results.stream()
                    .filter(r -> r.getStatus() != null && r.getStatus().getId() != 3)
                    .findFirst()
                    .orElse(null);
            
            if (firstFailure != null) {
                Integer statusId = firstFailure.getStatus().getId();
                finalStatus = mapJudge0StatusToSubmissionStatus(statusId);
            } else {
                finalStatus = SubmissionStatus.WRONG_ANSWER;
            }
            verdict = Verdict.FAILED;
        }
        
        // Store Judge0 results directly (for easy conversion to submissions array format)
        // Also store detailed test results for backward compatibility
        String judge0ResultsJson;
        String testResultsJson;
        try {
            // Store Judge0 results in Judge0SubmissionResult format
            judge0ResultsJson = objectMapper.writeValueAsString(results);
            // Also store detailed test results
            testResultsJson = objectMapper.writeValueAsString(testResults);
        } catch (JsonProcessingException e) {
            log.error("Error serializing results", e);
            judge0ResultsJson = "[]";
            testResultsJson = "[]";
        }
        
        // Update submission - store Judge0 results for submissions array format
        submission.setStatus(finalStatus);
        submission.setTestResults(judge0ResultsJson); // Store Judge0 format for easy conversion
        submission.setExecutionTime(maxExecutionTime);
        submission.setMemoryUsed(maxMemoryUsed);
        submission.setVerdict(verdict);
        submissionRepository.save(submission);
        
        log.info("Updated submission {} with status: {}, verdict: {}, passed: {}/{}", 
                submissionId, finalStatus, verdict, passedTestCases, totalTestCases);
    }
    
    private SubmissionStatus mapJudge0StatusToSubmissionStatus(Integer statusId) {
        return switch (statusId) {
            case 3 -> SubmissionStatus.ACCEPTED;
            case 4 -> SubmissionStatus.WRONG_ANSWER;
            case 5 -> SubmissionStatus.TIME_LIMIT_EXCEEDED;
            case 6 -> SubmissionStatus.COMPILATION_ERROR;
            case 7, 8, 9, 10, 11 -> SubmissionStatus.RUNTIME_ERROR;
            default -> SubmissionStatus.JUDGE_ERROR;
        };
    }
    
    @Transactional
    private void updateSubmissionStatus(UUID submissionId, SubmissionStatus status, 
                                       BigDecimal executionTime, Long memoryUsed, 
                                       String testResults, Verdict verdict, String errorMessage) {
        // Retry logic to handle race condition where submission might not be committed yet
        Submission submission = null;
        int maxRetries = 5;
        int retryCount = 0;
        long retryDelayMs = 100;
        
        while (submission == null && retryCount < maxRetries) {
            submission = submissionRepository.findById(submissionId).orElse(null);
            
            if (submission == null) {
                retryCount++;
                if (retryCount < maxRetries) {
                    try {
                        Thread.sleep(retryDelayMs);
                        retryDelayMs *= 2; // Exponential backoff
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        log.error("Interrupted while waiting for submission", e);
                        return;
                    }
                }
            }
        }
        
        if (submission == null) {
            log.error("Submission {} not found after {} retries, cannot update status", submissionId, maxRetries);
            return;
        }
        
        submission.setStatus(status);
        if (executionTime != null) {
            submission.setExecutionTime(executionTime);
        }
        if (memoryUsed != null) {
            submission.setMemoryUsed(memoryUsed);
        }
        if (testResults != null) {
            submission.setTestResults(testResults);
        }
        if (verdict != null) {
            submission.setVerdict(verdict);
        }
        
        submissionRepository.save(submission);
        log.info("Updated submission {} status to: {}", submissionId, status);
    }
    
    @lombok.Data
    @lombok.Builder
    private static class TestResult {
        private Integer testCaseIndex;
        private Integer statusId;
        private String statusDescription;
        private Boolean passed;
        private String stdout;
        private String stderr;
        private String compileOutput;
        private String time;
        private Long memory;
    }
}

