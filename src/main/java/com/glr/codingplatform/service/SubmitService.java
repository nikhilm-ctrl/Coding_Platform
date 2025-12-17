package com.glr.codingplatform.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.glr.codingplatform.dto.*;
import com.glr.codingplatform.entity.Submission;
import com.glr.codingplatform.enums.SubmissionStatus;
import com.glr.codingplatform.exception.ResourceNotFoundException;
import com.glr.codingplatform.repository.ProblemRepository;
import com.glr.codingplatform.repository.SubmissionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class SubmitService {

    private final SubmissionRepository submissionRepository;
    private final ProblemRepository problemRepository;
    private final SqsService sqsService;
    private final Judge0Client judge0Client;
    private final ObjectMapper objectMapper;
    
    /**
     * Submit a solution for evaluation
     * Creates DB record and sends to SQS queue
     * Test cases are provided in the request payload (same as Run service)
     */
    @Transactional
    public SubmitResponse submitSolution(SubmitRequest request) {
        log.debug("Submitting solution - problemId: {}, userId: {}, languageId: {}", 
                request.getProblemId(), request.getUserId(), request.getLanguageId());
        
        // Validate problem exists and is active
        problemRepository.findByIdAndIsActiveTrue(request.getProblemId())
                .orElseThrow(() -> new ResourceNotFoundException("Problem", request.getProblemId().toString()));
        
        // Create submission record in database
        Submission submission = Submission.builder()
                .userId(request.getUserId())
                .problemId(request.getProblemId())
                .code(request.getCode())
                .languageId(request.getLanguageId())
                .status(SubmissionStatus.PENDING)
                .build();
        
        Submission savedSubmission = submissionRepository.save(submission);
        // Flush to ensure the submission is persisted before sending to SQS
        submissionRepository.flush();
        log.info("Created submission record with id: {}", savedSubmission.getId());
        
        // Convert test cases from request to DTOs
        List<TestCaseDto> testCaseDtos = request.getTestCases().stream()
                .map(tc -> TestCaseDto.builder()
                        .input(tc.getInput())
                        .expectedOutput(tc.getExpectedOutput())
                        .isHidden(false) // Submit test cases are typically visible
                        .build())
                .collect(Collectors.toList());
        
        // Create submission message for SQS queue
        SqsSubmissionMessage message = SqsSubmissionMessage.builder()
                .submissionId(savedSubmission.getId())
                .userId(request.getUserId())
                .problemId(request.getProblemId())
                .code(request.getCode())
                .languageId(request.getLanguageId())
                .testCases(testCaseDtos)
                .build();
        
        // Send to SQS queue (after flush to ensure DB commit)
        boolean sentToSqs = sqsService.sendSubmissionMessage(message);
        if (!sentToSqs) {
            log.warn("Failed to send submission {} to SQS, but submission record created", 
                    savedSubmission.getId());
        }
        
        return SubmitResponse.builder()
                .submissionId(savedSubmission.getId())
                .status(SubmissionStatus.PENDING)
                .message("Submission received, queued for processing. Use GET /api/v1/submissions/{submissionId} to poll results.")
                .build();
    }
    
    /**
     * Get submission status by ID
     * Always polls Judge0 if status is PROCESSING (same as Run flow)
     */
    @Transactional
    public SubmissionResponse getSubmission(UUID submissionId) {
        log.debug("Getting submission status for id: {}", submissionId);
        
        Submission submission = submissionRepository.findById(submissionId)
                .orElseThrow(() -> new ResourceNotFoundException("Submission", submissionId.toString()));
        
        // If status is final, return DB data
        if (submission.getStatus() == SubmissionStatus.ACCEPTED || 
            submission.getStatus() == SubmissionStatus.WRONG_ANSWER ||
            submission.getStatus() == SubmissionStatus.COMPILATION_ERROR ||
            submission.getStatus() == SubmissionStatus.RUNTIME_ERROR ||
            submission.getStatus() == SubmissionStatus.TIME_LIMIT_EXCEEDED ||
            submission.getStatus() == SubmissionStatus.MEMORY_LIMIT_EXCEEDED ||
            submission.getStatus() == SubmissionStatus.JUDGE_ERROR) {
            return buildSubmissionResponse(submission);
        }
        
        // If processing, poll Judge0 for latest status (same as Run flow)
        if (submission.getToken() != null && !submission.getToken().isEmpty() && 
            submission.getStatus() == SubmissionStatus.PROCESSING) {
            try {
                log.debug("Polling Judge0 for submission: {}", submissionId);
                List<Judge0Client.Judge0SubmissionResult> results = judge0Client.getBatchSubmissions(submission.getToken());
                
                if (results != null && !results.isEmpty()) {
                    // Check if all are complete
                    boolean allComplete = results.stream()
                            .allMatch(r -> r.getStatus() != null && r.getStatus().getId() != null && r.getStatus().getId() >= 3);
                    
                    if (allComplete) {
                        // Results are already processed by worker service, just refresh from DB
                        submission = submissionRepository.findById(submissionId)
                                .orElseThrow(() -> new ResourceNotFoundException("Submission", submissionId.toString()));
                    }
                }
            } catch (Exception e) {
                log.error("Error polling Judge0 for submission: {}", submissionId, e);
                // Return DB data if polling fails
            }
        }
        
        return buildSubmissionResponse(submission);
    }
    
    private SubmissionResponse buildSubmissionResponse(Submission submission) {
        // Parse testResults JSON to extract submissions array (Judge0 format)
        List<SubmissionResponse.SubmissionResult> submissions = null;
        if (submission.getTestResults() != null && !submission.getTestResults().isEmpty()) {
            try {
                // Parse testResults JSON which contains Judge0SubmissionResult format
                List<Judge0Client.Judge0SubmissionResult> judge0Results = 
                    objectMapper.readValue(submission.getTestResults(), 
                        objectMapper.getTypeFactory().constructCollectionType(List.class, 
                            Judge0Client.Judge0SubmissionResult.class));
                
                // Convert to SubmissionResponse format
                submissions = judge0Results.stream()
                        .map(result -> {
                            SubmissionResponse.StatusInfo statusInfo = null;
                            if (result.getStatus() != null) {
                                statusInfo = SubmissionResponse.StatusInfo.builder()
                                        .id(result.getStatus().getId())
                                        .description(result.getStatus().getDescription())
                                        .build();
                            }
                            return SubmissionResponse.SubmissionResult.builder()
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
            } catch (Exception e) {
                log.warn("Error parsing testResults for submission: {}", submission.getId(), e);
            }
        }
        
        return SubmissionResponse.builder()
                .submissionId(submission.getId())
                .userId(submission.getUserId())
                .problemId(submission.getProblemId())
                .code(submission.getCode())
                .languageId(submission.getLanguageId())
                .batchTokens(submission.getToken())
                .status(submission.getStatus())
                .submissions(submissions)
                .executionTime(submission.getExecutionTime())
                .memoryUsed(submission.getMemoryUsed())
                .verdict(submission.getVerdict())
                .createdAt(submission.getCreatedAt())
                .updatedAt(submission.getUpdatedAt())
                .build();
    }
}

