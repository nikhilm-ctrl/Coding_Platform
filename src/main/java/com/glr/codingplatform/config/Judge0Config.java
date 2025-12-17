package com.glr.codingplatform.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Data
@Configuration
@ConfigurationProperties(prefix = "judge0.api")
public class Judge0Config {
    
    private String baseUrl;
    private String rapidapiKey;
    private String rapidapiHost;
    private Integer timeout;
    private Retry retry = new Retry();
    
    @Data
    public static class Retry {
        private Integer maxAttempts = 3;
        private Long backoffDelay = 1000L;
    }
}
