package com.glr.codingplatform.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SubmitRequest {
    
    @NotNull(message = "Problem ID is required")
    private UUID problemId;
    
    @NotBlank(message = "Code is required")
    private String code;
    
    @NotNull(message = "Language ID is required")
    private Integer languageId;
    
    @NotNull(message = "User ID is required")
    private UUID userId;
    
    @NotNull(message = "Test cases are required")
    @NotEmpty(message = "At least one test case is required")
    @Valid
    private List<SubmitTestCaseDto> testCases;
    
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SubmitTestCaseDto {
        @NotBlank(message = "Test case input is required")
        private String input;
        
        @NotBlank(message = "Test case expected output is required")
        private String expectedOutput;
    }
}

