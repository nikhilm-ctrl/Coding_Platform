package com.glr.codingplatform.dto;

import com.glr.codingplatform.enums.Difficulty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProblemDto {

    private UUID id;
    private String title;
    private String description;
    private Difficulty difficulty;
    private String exampleInput;
    private String exampleOutput;
    private List<TestCaseDto> testCases; // Test cases fetched from database
    private java.util.Map<Integer, String> codeTemplates; // Language ID -> Template code
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
