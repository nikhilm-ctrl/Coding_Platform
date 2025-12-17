package com.glr.codingplatform.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.UUID;

/**
 * Message payload sent to SQS queue for async submission processing
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SqsSubmissionMessage {
    private UUID submissionId;
    private UUID userId;
    private UUID problemId;
    private String code;
    private Integer languageId;
    private List<TestCaseDto> testCases;
}

