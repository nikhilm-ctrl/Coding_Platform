package com.glr.codingplatform.dto;

import jakarta.validation.Valid;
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
public class TestCasesWrapper {
    
    @NotNull(message = "Test cases array is required")
    @NotEmpty(message = "At least one test case is required")
    @Valid
    private List<TestCaseDto> testCases; // JSON: { "testCases": [...] }
}

