package com.glr.codingplatform.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.glr.codingplatform.dto.SqsSubmissionMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.DeleteMessageRequest;
import software.amazon.awssdk.services.sqs.model.Message;
import software.amazon.awssdk.services.sqs.model.QueueDoesNotExistException;
import software.amazon.awssdk.services.sqs.model.ReceiveMessageRequest;
import software.amazon.awssdk.services.sqs.model.ReceiveMessageResponse;

import java.util.List;

/**
 * Worker service that continuously polls SQS queue and processes submissions
 * This service runs independently and processes messages from the queue
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SqsListenerService {
    
    private final SqsClient sqsClient;
    private final ObjectMapper objectMapper;
    private final SubmissionWorkerService workerService;
    
    @Value("${aws.sqs.submission-queue-url:}")
    private String queueUrl;
    
    @Value("${aws.sqs.max-messages:10}")
    private int maxMessages;
    
    @Value("${aws.sqs.wait-time-seconds:20}")
    private int waitTimeSeconds;
    
    /**
     * Scheduled task that polls SQS queue for new messages
     * Runs every 2 seconds and uses long polling (20 seconds wait time)
     */
    @Scheduled(fixedRate = 2000) // Poll every 2 seconds
    public void pollQueue() {
        // Skip if queue URL is not configured
        if (queueUrl == null || queueUrl.isEmpty()) {
            return;
        }
        
        try {
            // Receive messages from SQS with long polling
            ReceiveMessageRequest receiveRequest = ReceiveMessageRequest.builder()
                    .queueUrl(queueUrl)
                    .maxNumberOfMessages(maxMessages)
                    .waitTimeSeconds(waitTimeSeconds) // Long polling
                    .build();
            
            ReceiveMessageResponse response = sqsClient.receiveMessage(receiveRequest);
            List<Message> messages = response.messages();
            
            if (messages.isEmpty()) {
                return; // No messages available
            }
            
            log.debug("Received {} message(s) from SQS queue", messages.size());
            
            // Process each message
            for (Message message : messages) {
                try {
                    // Deserialize message body
                    SqsSubmissionMessage submissionMessage = objectMapper.readValue(
                            message.body(), 
                            SqsSubmissionMessage.class);
                    
                    log.info("Processing submission {} from SQS", submissionMessage.getSubmissionId());
                    
                    // Process submission asynchronously
                    workerService.processSubmission(submissionMessage)
                            .thenRun(() -> {
                                // Delete message from queue after successful processing
                                deleteMessage(message.receiptHandle());
                            })
                            .exceptionally(ex -> {
                                log.error("Error processing submission {} from SQS", 
                                        submissionMessage.getSubmissionId(), ex);
                                // Don't delete message - it will become visible again after visibility timeout
                                return null;
                            });
                    
                } catch (Exception e) {
                    log.error("Error deserializing or processing SQS message: {}", message.messageId(), e);
                    // Delete malformed message to prevent infinite retries
                    deleteMessage(message.receiptHandle());
                }
            }
            
        } catch (QueueDoesNotExistException e) {
            // Queue doesn't exist - log warning once per minute to avoid spam
            log.warn("SQS queue does not exist: {}. Please create the queue in LocalStack. " +
                    "Queue will be created automatically or check your configuration.", queueUrl);
        } catch (Exception e) {
            log.error("Error polling SQS queue", e);
        }
    }
    
    /**
     * Delete message from SQS queue after successful processing
     */
    private void deleteMessage(String receiptHandle) {
        try {
            DeleteMessageRequest deleteRequest = DeleteMessageRequest.builder()
                    .queueUrl(queueUrl)
                    .receiptHandle(receiptHandle)
                    .build();
            
            sqsClient.deleteMessage(deleteRequest);
            log.debug("Deleted message from SQS queue");
            
        } catch (Exception e) {
            log.error("Error deleting message from SQS queue", e);
        }
    }
}

