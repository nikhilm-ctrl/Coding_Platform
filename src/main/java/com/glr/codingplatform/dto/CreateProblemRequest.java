package com.glr.codingplatform.dto;

import com.glr.codingplatform.enums.Difficulty;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CreateProblemRequest {

    @NotBlank(message = "Title is required")
    @Size(min = 5, max = 255, message = "Title must be between 5 and 255 characters")
    private String title;

    @NotBlank(message = "Description is required")
    @Size(min = 10, message = "Description must be at least 10 characters")
    private String description;

    @NotNull(message = "Difficulty is required")
    private Difficulty difficulty;

    @NotNull(message = "Test cases are required")
    @Valid
    private TestCasesWrapper testCasesWrapper;

    private String exampleInput;
    private String exampleOutput;
    
    // Code templates per language: {"71": "template for Python", "62": "template for Java", ...}
    // Template should contain {{USER_CODE}} placeholder where user's function will be inserted
    private java.util.Map<Integer, String> codeTemplates;
}
