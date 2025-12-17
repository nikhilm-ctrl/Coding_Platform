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

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RunRequest {
    @NotBlank(message = "Code is required")
    private String code;

    @NotNull(message = "Language ID is required")
    private Integer languageId;

    @NotNull(message = "Test cases are required")
    @NotEmpty(message = "At least one test case is required")
    @Valid
    private List<RunTestCaseDto> testCases;
    
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class RunTestCaseDto {
        @NotBlank(message = "Test case input is required")
        private String input;
        
        private String expectedOutput; // Optional for run service
    }
}

