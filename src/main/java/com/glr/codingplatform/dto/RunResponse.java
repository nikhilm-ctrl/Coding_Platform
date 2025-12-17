package com.glr.codingplatform.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.glr.codingplatform.enums.RunStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RunResponse {
    private String batchTokens; // Comma-separated tokens for batch results
    private List<SubmissionResult> submissions; // Clean array format like Judge0
    private RunStatus status;
    private String message;
    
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

