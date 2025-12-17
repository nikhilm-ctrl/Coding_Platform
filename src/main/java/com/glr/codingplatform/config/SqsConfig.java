package com.glr.codingplatform.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.sqs.SqsClient;

import java.net.URI;

@Configuration
public class SqsConfig {
    
    @Value("${aws.sqs.region:us-east-1}")
    private String region;
    
    @Value("${aws.sqs.access-key:}")
    private String accessKey;
    
    @Value("${aws.sqs.secret-key:}")
    private String secretKey;
    
    @Value("${aws.sqs.endpoint:}")
    private String endpoint;
    
    @Bean
    public SqsClient sqsClient() {
        var builder = SqsClient.builder()
                .region(Region.of(region))
                .httpClient(UrlConnectionHttpClient.builder().build()); // Explicitly use URL connection HTTP client
        
        // If endpoint is provided (e.g., LocalStack), use it
        if (endpoint != null && !endpoint.isEmpty()) {
            builder.endpointOverride(URI.create(endpoint));
        }
        
        // If credentials are provided, use them (for LocalStack or IAM user)
        if (accessKey != null && !accessKey.isEmpty() && 
            secretKey != null && !secretKey.isEmpty()) {
            AwsBasicCredentials credentials = AwsBasicCredentials.create(accessKey, secretKey);
            builder.credentialsProvider(StaticCredentialsProvider.create(credentials));
        }
        // Otherwise, use default credential chain (IAM role, environment variables, etc.)
        
        return builder.build();
    }
}

