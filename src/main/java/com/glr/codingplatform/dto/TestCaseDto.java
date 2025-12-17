package com.glr.codingplatform.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TestCaseDto {

    @NotBlank(message = "Test case input is required")
    private String input;

    @NotBlank(message = "Test case expected output is required")
    private String expectedOutput;

    private Boolean isHidden; // Whether this is a hidden test case

    private String description; // Optional description for the test case
}
