package com.glr.codingplatform.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.glr.codingplatform.enums.SubmissionStatus;
import com.glr.codingplatform.enums.Verdict;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SubmissionResponse {
    private UUID submissionId;
    private UUID userId;
    private UUID problemId;
    private String code;
    private Integer languageId;
    private String batchTokens; // Comma-separated tokens
    private SubmissionStatus status;
    private List<SubmissionResult> submissions; // Clean array format like Judge0
    private BigDecimal executionTime;
    private Long memoryUsed;
    private Verdict verdict;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SubmissionResult {
        private String token;
        private StatusInfo status;
        private String stdout;
        private String stderr;
        @JsonProperty("compile_output")
        private String compileOutput;
        private String time;
        private Long memory;
    }
    
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class StatusInfo {
        private Integer id;
        private String description;
    }
}

