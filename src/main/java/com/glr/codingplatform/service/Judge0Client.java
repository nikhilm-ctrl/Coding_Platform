package com.glr.codingplatform.service;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.glr.codingplatform.config.Judge0Config;
import com.glr.codingplatform.dto.LanguageDto;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;
import reactor.util.retry.Retry;

import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

@Slf4j
@Component
@RequiredArgsConstructor
public class Judge0Client {
    
    private final WebClient.Builder webClientBuilder;
    private final Judge0Config judge0Config;
    
    private WebClient getWebClient() {
        WebClient.Builder builder = webClientBuilder
                .baseUrl(judge0Config.getBaseUrl())
                .defaultHeader("Content-Type", "application/json");
        
        // Add RapidAPI headers if configured
        if (judge0Config.getRapidapiKey() != null && !judge0Config.getRapidapiKey().isEmpty()) {
            builder.defaultHeader("X-RapidAPI-Key", judge0Config.getRapidapiKey())
                   .defaultHeader("X-RapidAPI-Host", judge0Config.getRapidapiHost());
        }
        
        return builder.build();
    }
    
    public List<LanguageDto> getLanguages() {
        log.debug("Fetching languages from Judge0 API");
        
        try {
            LanguageDto[] languages = getWebClient()
                    .get()
                    .uri("/languages")
                    .retrieve()
                    .onStatus(HttpStatusCode::isError, response -> {
                        log.error("Error fetching languages from Judge0: {}", response.statusCode());
                        return Mono.error(new RuntimeException("Failed to fetch languages from Judge0"));
                    })
                    .bodyToMono(LanguageDto[].class)
                    .timeout(Duration.ofMillis(judge0Config.getTimeout()))
                    .retryWhen(Retry.fixedDelay(judge0Config.getRetry().getMaxAttempts(), 
                            Duration.ofMillis(judge0Config.getRetry().getBackoffDelay())))
                    .block();
            
            if (languages == null || languages.length == 0) {
                log.warn("No languages returned from Judge0");
                return List.of();
            }
            
            log.debug("Successfully fetched {} languages from Judge0", languages.length);
            return Arrays.asList(languages);
            
        } catch (Exception e) {
            log.error("Exception while fetching languages from Judge0", e);
            throw new RuntimeException("Failed to fetch languages from Judge0: " + e.getMessage(), e);
        }
    }
    
    /**
     * Submit batch of submissions to Judge0
     * @param submissions List of submission requests
     * @return List of tokens returned by Judge0
     */
    public List<Judge0SubmissionResponse> submitBatch(List<Judge0SubmissionRequest> submissions) {
        log.debug("Submitting batch of {} submissions to Judge0", submissions.size());
        
        try {
            Map<String, Object> requestBody = Map.of("submissions", submissions);
            
            Judge0SubmissionResponse[] responses = getWebClient()
                    .post()
                    .uri("/submissions/batch")
                    .bodyValue(requestBody)
                    .retrieve()
                    .onStatus(HttpStatusCode::is5xxServerError, response -> {
                        log.error("Judge0 server error: {}", response.statusCode());
                        if (response.statusCode().value() == 503) {
                            return Mono.error(new Judge0QueueFullException("Judge0 queue is full"));
                        }
                        return Mono.error(new RuntimeException("Judge0 server error: " + response.statusCode()));
                    })
                    .onStatus(HttpStatusCode::is4xxClientError, response -> {
                        log.error("Judge0 client error: {}", response.statusCode());
                        return Mono.error(new RuntimeException("Judge0 client error: " + response.statusCode()));
                    })
                    .bodyToMono(Judge0SubmissionResponse[].class)
                    .timeout(Duration.ofMillis(judge0Config.getTimeout()))
                    .retryWhen(Retry.fixedDelay(judge0Config.getRetry().getMaxAttempts(), 
                            Duration.ofMillis(judge0Config.getRetry().getBackoffDelay())))
                    .block();
            
            if (responses == null || responses.length == 0) {
                log.warn("No tokens returned from Judge0");
                return List.of();
            }
            
            log.debug("Successfully submitted batch, received {} tokens", responses.length);
            return Arrays.asList(responses);
            
        } catch (Judge0QueueFullException e) {
            throw e;
        } catch (Exception e) {
            log.error("Exception while submitting batch to Judge0", e);
            throw new RuntimeException("Failed to submit batch to Judge0: " + e.getMessage(), e);
        }
    }
    
    /**
     * Get submission result by token
     * @param token Judge0 submission token
     * @return Submission result
     */
    public Judge0SubmissionResult getSubmission(String token) {
        log.debug("Fetching submission result for token: {}", token);
        
        try {
            Judge0SubmissionResult result = getWebClient()
                    .get()
                    .uri("/submissions/{token}", token)
                    .retrieve()
                    .onStatus(HttpStatusCode::isError, response -> {
                        log.error("Error fetching submission from Judge0: {}", response.statusCode());
                        return Mono.error(new RuntimeException("Failed to fetch submission from Judge0"));
                    })
                    .bodyToMono(Judge0SubmissionResult.class)
                    .timeout(Duration.ofMillis(judge0Config.getTimeout()))
                    .block();
            
            if (result == null) {
                throw new RuntimeException("No result returned from Judge0 for token: " + token);
            }
            
            log.debug("Successfully fetched submission result for token: {}, status: {}", 
                    token, result.getStatus() != null ? result.getStatus().getId() : "unknown");
            return result;
            
        } catch (Exception e) {
            log.error("Exception while fetching submission from Judge0", e);
            throw new RuntimeException("Failed to fetch submission from Judge0: " + e.getMessage(), e);
        }
    }
    
    /**
     * Get batch of submission results by tokens
     * @param tokens Comma-separated list of tokens
     * @return List of submission results
     */
    public List<Judge0SubmissionResult> getBatchSubmissions(String tokens) {
        log.debug("Fetching batch submission results for tokens: {}", tokens);
        
        try {
            // Judge0 batch API returns either array directly or wrapped in { "submissions": [...] }
            // Try array first, fallback to wrapper
            try {
                Judge0SubmissionResult[] results = getWebClient()
                        .get()
                        .uri(uriBuilder -> uriBuilder
                                .path("/submissions/batch")
                                .queryParam("tokens", tokens)
                                .build())
                        .retrieve()
                        .onStatus(HttpStatusCode::isError, response -> {
                            log.error("Error fetching batch submissions from Judge0: {}", response.statusCode());
                            return Mono.error(new RuntimeException("Failed to fetch batch submissions from Judge0"));
                        })
                        .bodyToMono(Judge0SubmissionResult[].class)
                        .timeout(Duration.ofMillis(judge0Config.getTimeout()))
                        .block();
                
                if (results != null && results.length > 0) {
                    log.debug("Successfully fetched {} submission results (array format)", results.length);
                    return Arrays.asList(results);
                }
            } catch (Exception e) {
                log.debug("Array format failed, trying wrapped format: {}", e.getMessage());
            }
            
            // Try wrapped format { "submissions": [...] }
            Judge0BatchResponse wrapper = getWebClient()
                    .get()
                    .uri(uriBuilder -> uriBuilder
                            .path("/submissions/batch")
                            .queryParam("tokens", tokens)
                            .build())
                    .retrieve()
                    .onStatus(HttpStatusCode::isError, response -> {
                        log.error("Error fetching batch submissions from Judge0: {}", response.statusCode());
                        return Mono.error(new RuntimeException("Failed to fetch batch submissions from Judge0"));
                    })
                    .bodyToMono(Judge0BatchResponse.class)
                    .timeout(Duration.ofMillis(judge0Config.getTimeout()))
                    .block();
            
            if (wrapper != null && wrapper.getSubmissions() != null && !wrapper.getSubmissions().isEmpty()) {
                log.debug("Successfully fetched {} submission results (wrapped format)", wrapper.getSubmissions().size());
                return wrapper.getSubmissions();
            }
            
            log.warn("No results returned from Judge0 for tokens: {}", tokens);
            return List.of();
            
        } catch (Exception e) {
            log.error("Exception while fetching batch submissions from Judge0", e);
            throw new RuntimeException("Failed to fetch batch submissions from Judge0: " + e.getMessage(), e);
        }
    }
    
    // DTOs for Judge0 API
    
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Judge0SubmissionRequest {
        @JsonProperty("source_code")
        private String sourceCode;
        
        @JsonProperty("language_id")
        private Integer languageId;
        
        private String stdin;
        
        @JsonProperty("expected_output")
        private String expectedOutput;
    }
    
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Judge0SubmissionResponse {
        private String token;
        private Judge0Status status;
    }
    
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Judge0Status {
        private Integer id;
        private String description;
    }
    
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Judge0SubmissionResult {
        private String token;
        private Judge0Status status;
        private String stdout;
        private String stderr;
        @JsonProperty("compile_output")
        private String compileOutput;
        private String time;
        private Long memory;
    }
    
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Judge0BatchResponse {
        private List<Judge0SubmissionResult> submissions;
    }
    
    public static class Judge0QueueFullException extends RuntimeException {
        public Judge0QueueFullException(String message) {
            super(message);
        }
    }
}

