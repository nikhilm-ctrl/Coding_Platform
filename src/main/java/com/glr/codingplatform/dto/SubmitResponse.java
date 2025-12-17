package com.glr.codingplatform.dto;

import com.glr.codingplatform.enums.SubmissionStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SubmitResponse {
    private UUID submissionId;
    private String batchTokens; // Comma-separated tokens for batch results
    private SubmissionStatus status;
    private String message;
}

