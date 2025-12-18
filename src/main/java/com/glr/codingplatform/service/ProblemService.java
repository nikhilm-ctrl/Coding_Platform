package com.glr.codingplatform.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.glr.codingplatform.config.DefaultCodeTemplates;
import com.glr.codingplatform.dto.*;
import com.glr.codingplatform.entity.Problem;
import com.glr.codingplatform.entity.TestCase;
import com.glr.codingplatform.enums.Difficulty;
import com.glr.codingplatform.exception.BusinessException;
import com.glr.codingplatform.exception.ResourceNotFoundException;
import com.glr.codingplatform.repository.ProblemRepository;
import com.glr.codingplatform.repository.TestCaseRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class ProblemService {

    private final ProblemRepository problemRepository;
    private final TestCaseRepository testCaseRepository;
    private final Judge0Client judge0Client;
    private final ObjectMapper objectMapper;
    private final DefaultCodeTemplates defaultCodeTemplates;


    @Transactional(readOnly = true)
    public ProblemDto getProblemById(UUID id) {
        log.debug("Fetching problem with id: {}", id);

        Problem problem = problemRepository.findByIdAndIsActiveTrue(id)
                .orElseThrow(() -> new ResourceNotFoundException("Problem", id.toString()));

        return mapToDto(problem);
    }

    @Transactional(readOnly = true)
    public ProblemListResponse getAllProblems(int page, int size, String sortBy, String sortDir,
            Difficulty difficulty, String searchTerm) {
        log.debug("Fetching problems - page: {}, size: {}, sortBy: {}, difficulty: {}, searchTerm: {}",
                page, size, sortBy, difficulty, searchTerm);

        // Validate and set default values
        page = Math.max(0, page);
        size = Math.max(1, Math.min(size, 100)); // Limit page size to 100

        // For native queries, we use unsorted Pageable to avoid column name conflicts
        // Sorting is handled in the native query itself (ORDER BY p.created_at DESC)
        Pageable pageable = PageRequest.of(page, size);

        Page<Problem> problemPage = problemRepository.findActiveProblemsWithFilters(
                difficulty != null ? difficulty.name() : null, searchTerm, pageable);

        List<ProblemDto> problemDtos = problemPage.getContent().stream()
                .map(this::mapToDto)
                .toList();

        return ProblemListResponse.builder()
                .problems(problemDtos)
                .currentPage(problemPage.getNumber())
                .totalPages(problemPage.getTotalPages())
                .totalElements(problemPage.getTotalElements())
                .pageSize(problemPage.getSize())
                .hasNext(problemPage.hasNext())
                .hasPrevious(problemPage.hasPrevious())
                .build();
    }

    @Transactional
    public ProblemDto createProblem(CreateProblemRequest request) {
        log.debug("Creating new problem with title: {}", request.getTitle());

        // Pre-check 1: Check if problem with same title already exists
        if (problemRepository.existsByTitleIgnoreCase(request.getTitle())) {
            throw new BusinessException(
                    "Problem with title '" + request.getTitle() + "' already exists",
                    "DUPLICATE_PROBLEM_TITLE");
        }

        // Pre-check 2: Validate test cases
        validateTestCases(request.getTestCasesWrapper());

        // Serialize code templates to JSON string
        String codeTemplatesJson = null;
        if (request.getCodeTemplates() != null && !request.getCodeTemplates().isEmpty()) {
            try {
                codeTemplatesJson = objectMapper.writeValueAsString(request.getCodeTemplates());
            } catch (Exception e) {
                log.warn("Failed to serialize code templates, continuing without templates: {}", e.getMessage());
            }
        }
        
        // Create problem entity
        Problem problem = Problem.builder()
                .title(request.getTitle())
                .description(request.getDescription())
                .difficulty(request.getDifficulty())
                .exampleInput(request.getExampleInput())
                .exampleOutput(request.getExampleOutput())
                .codeTemplates(codeTemplatesJson)
                .isActive(true)
                .build();

        // Save problem first to get the ID
        Problem savedProblem = problemRepository.save(problem);

        // Create and save test case entities
        List<TestCaseDto> testCaseDtos = request.getTestCasesWrapper().getTestCases();
        List<TestCase> testCases = new ArrayList<>();

        for (int i = 0; i < testCaseDtos.size(); i++) {
            TestCaseDto dto = testCaseDtos.get(i);
            TestCase testCase = TestCase.builder()
                    .problemId(savedProblem.getId())
                    .input(dto.getInput())
                    .expectedOutput(dto.getExpectedOutput())
                    .isHidden(dto.getIsHidden() != null ? dto.getIsHidden() : false)
                    .orderIndex(i)
                    .build();
            testCases.add(testCase);
        }

        testCaseRepository.saveAll(testCases);

        log.info("Successfully created problem with id: {} and {} test cases",
                savedProblem.getId(),
                testCases.size());

        return mapToDto(savedProblem);
    }

    @Transactional(readOnly = true)
    public List<LanguageDto> getLanguages() {
        log.debug("Fetching supported languages from Judge0");
        // Fetch all languages from Judge0
        List<LanguageDto> all = judge0Client.getLanguages();

        // Only support: C, C++, Java, JavaScript, Go, Python, .NET (C#)
        // Common Judge0 language IDs (can be adjusted if your Judge0 instance differs):
        // C: 50, C++: 54, Java: 62, JavaScript: 63, Go: 60, Python 3: 71, C# (.NET): 51
        List<Integer> allowedIds = List.of(50, 54, 60, 62, 63, 71, 51);

        List<LanguageDto> filtered = all.stream()
                .filter(lang -> lang.getId() != null && allowedIds.contains(lang.getId()))
                .toList();

        log.debug("Filtered supported languages to {} entries (C, C++, Java, JS, Go, Python, .NET)",
                filtered.size());

        return filtered;
    }

    /**
     * Validates test cases structure
     * Pre-checks:
     * - At least one test case must exist
     * - Each test case must have input and expectedOutput
     * - Input and expectedOutput cannot be blank
     */
    private void validateTestCases(TestCasesWrapper testCasesWrapper) {
        if (testCasesWrapper == null || testCasesWrapper.getTestCases() == null) {
            throw new BusinessException("Test cases are required", "INVALID_TEST_CASES");
        }

        List<TestCaseDto> testCases = testCasesWrapper.getTestCases();

        if (testCases.isEmpty()) {
            throw new BusinessException("At least one test case is required", "EMPTY_TEST_CASES");
        }

        // Validate each test case
        for (int i = 0; i < testCases.size(); i++) {
            TestCaseDto testCase = testCases.get(i);
            if (testCase == null) {
                throw new BusinessException(
                        String.format("Test case at index %d is null", i),
                        "NULL_TEST_CASE");
            }

            if (testCase.getInput() == null || testCase.getInput().isBlank()) {
                throw new BusinessException(
                        String.format("Test case %d: input is required and cannot be blank", i + 1),
                        "INVALID_TEST_CASE_INPUT");
            }

            if (testCase.getExpectedOutput() == null || testCase.getExpectedOutput().isBlank()) {
                throw new BusinessException(
                        String.format("Test case %d: expected output is required and cannot be blank", i + 1),
                        "INVALID_TEST_CASE_OUTPUT");
            }
        }
    }

    private ProblemDto mapToDto(Problem problem) {
        // Fetch test cases for this problem from database
        List<TestCase> testCases = testCaseRepository.findByProblemIdOrderByOrderIndexAsc(problem.getId());
        
        // Convert test cases to DTOs
        List<TestCaseDto> testCaseDtos = testCases.stream()
                .map(tc -> TestCaseDto.builder()
                        .input(tc.getInput())
                        .expectedOutput(tc.getExpectedOutput())
                        .isHidden(tc.getIsHidden())
                        .build())
                .toList();
        
        // Deserialize code templates from JSON string
        Map<Integer, String> problemTemplates = null;
        if (problem.getCodeTemplates() != null && !problem.getCodeTemplates().isEmpty()) {
            try {
                problemTemplates = objectMapper.readValue(
                        problem.getCodeTemplates(),
                        new TypeReference<Map<Integer, String>>() {}
                );
            } catch (Exception e) {
                log.warn("Failed to deserialize code templates for problem {}: {}", 
                        problem.getId(), e.getMessage());
            }
        }
        
        // Merge problem-specific templates with default templates
        // Problem-specific templates take precedence, defaults are fallback
        Map<Integer, String> mergedTemplates = mergeTemplatesWithDefaults(problemTemplates);
        
        return ProblemDto.builder()
                .id(problem.getId())
                .title(problem.getTitle())
                .description(problem.getDescription())
                .difficulty(problem.getDifficulty())
                .exampleInput(problem.getExampleInput())
                .exampleOutput(problem.getExampleOutput())
                .testCases(testCaseDtos)
                .codeTemplates(mergedTemplates)
                .createdAt(problem.getCreatedAt())
                .updatedAt(problem.getUpdatedAt())
                .build();
    }

    /**
     * Merge problem-specific templates with default templates
     * Problem-specific templates take precedence, defaults are used as fallback
     */
    private Map<Integer, String> mergeTemplatesWithDefaults(Map<Integer, String> problemTemplates) {
        // Start with all default templates
        Map<Integer, String> merged = new HashMap<>(defaultCodeTemplates.getAllDefaultTemplates());
        
        // Override with problem-specific templates if they exist
        if (problemTemplates != null && !problemTemplates.isEmpty()) {
            merged.putAll(problemTemplates);
        }
        
        return merged;
    }
    
    private String validateSortField(String sortBy) {
        if (sortBy == null || sortBy.isBlank()) {
            return "createdAt";
        }

        // Whitelist allowed sort fields
        return switch (sortBy.toLowerCase()) {
            case "title", "difficulty", "createdat", "created_at" -> sortBy;
            default -> "createdAt";
        };
    }
    

    private Sort.Direction validateSortDirection(String sortDir) {
        if (sortDir == null || sortDir.isBlank()) {
            return Sort.Direction.DESC;
        }

        return sortDir.equalsIgnoreCase("asc") ? Sort.Direction.ASC : Sort.Direction.DESC;
    }
}
