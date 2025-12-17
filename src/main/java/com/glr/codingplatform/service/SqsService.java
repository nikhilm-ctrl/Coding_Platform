package com.glr.codingplatform.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.glr.codingplatform.dto.SqsSubmissionMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.SendMessageRequest;
import software.amazon.awssdk.services.sqs.model.SendMessageResponse;

/**
 * Service for sending messages to AWS SQS queue
 * Handles submission messages for async processing
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SqsService {
    
    private final SqsClient sqsClient;
    private final ObjectMapper objectMapper;
    
    @Value("${aws.sqs.submission-queue-url:}")
    private String queueUrl;
    
    /**
     * Send submission message to SQS queue
     * Returns true if sent successfully, false otherwise
     */
    public boolean sendSubmissionMessage(SqsSubmissionMessage message) {
        // If queue URL is not configured, return false (will use fallback)
        if (queueUrl == null || queueUrl.isEmpty()) {
            log.debug("SQS queue URL not configured, skipping SQS send");
            return false;
        }
        
        try {
            // Serialize message to JSON
            String messageBody = objectMapper.writeValueAsString(message);
            
            // Send to SQS
            SendMessageRequest request = SendMessageRequest.builder()
                    .queueUrl(queueUrl)
                    .messageBody(messageBody)
                    .build();
            
            SendMessageResponse response = sqsClient.sendMessage(request);
            log.info("Sent submission {} to SQS queue, messageId: {}", 
                    message.getSubmissionId(), response.messageId());
            return true;
            
        } catch (Exception e) {
            log.error("Error sending message to SQS for submission: {}", 
                    message.getSubmissionId(), e);
            return false;
        }
    }
}

