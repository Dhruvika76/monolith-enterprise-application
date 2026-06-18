/*
 * |-------------------------------------------------
 * | Copyright © 2024 Cloud Migration. All rights reserved.
 * |-------------------------------------------------
 */
package com.mycompany.entapp.snowman.infrastructure.aws;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.SendMessageRequest;
import software.amazon.awssdk.services.sqs.model.SendMessageResponse;
import software.amazon.awssdk.services.sqs.model.MessageAttributeValue;

import java.util.HashMap;
import java.util.Map;

/**
 * AWS SQS client wrapper for sending messages to SQS queues
 * Replaces JMS functionality with cloud-native AWS SQS
 */
public class SqsClientWrapper {

    private static final Logger LOG = LoggerFactory.getLogger(SqsClientWrapper.class);
    private static final ObjectMapper objectMapper = new ObjectMapper();
    
    private SqsClient sqsClient;
    private String region;

    public SqsClientWrapper(String region) {
        this.region = region;
        this.sqsClient = SqsClient.builder()
                .region(Region.of(region))
                .build();
    }

    /**
     * Send message to SQS queue
     * @param queueUrl The URL of the SQS queue
     * @param messageBody The message body (will be serialized to JSON)
     * @param correlationId Optional correlation ID for message tracking
     * @return Message ID from SQS
     */
    public String sendMessage(String queueUrl, Object messageBody, String correlationId) {
        try {
            String messageBodyJson = objectMapper.writeValueAsString(messageBody);
            
            SendMessageRequest.Builder requestBuilder = SendMessageRequest.builder()
                    .queueUrl(queueUrl)
                    .messageBody(messageBodyJson);
            
            // Add correlation ID as message attribute if provided
            if (correlationId != null && !correlationId.isEmpty()) {
                Map<String, MessageAttributeValue> messageAttributes = new HashMap<>();
                messageAttributes.put("CorrelationId", MessageAttributeValue.builder()
                        .dataType("String")
                        .stringValue(correlationId)
                        .build());
                requestBuilder.messageAttributes(messageAttributes);
            }
            
            SendMessageResponse response = sqsClient.sendMessage(requestBuilder.build());
            LOG.info("Message sent to SQS queue: {} with MessageId: {}", queueUrl, response.messageId());
            return response.messageId();
            
        } catch (Exception e) {
            LOG.error("Error sending message to SQS queue: {}", queueUrl, e);
            throw new RuntimeException("Failed to send message to SQS", e);
        }
    }

    /**
     * Send message with custom attributes
     * @param queueUrl The URL of the SQS queue
     * @param messageBody The message body
     * @param messageAttributes Custom message attributes
     * @return Message ID from SQS
     */
    public String sendMessageWithAttributes(String queueUrl, Object messageBody, 
                                           Map<String, String> messageAttributes) {
        try {
            String messageBodyJson = objectMapper.writeValueAsString(messageBody);
            
            Map<String, MessageAttributeValue> sqsAttributes = new HashMap<>();
            if (messageAttributes != null) {
                for (Map.Entry<String, String> entry : messageAttributes.entrySet()) {
                    sqsAttributes.put(entry.getKey(), MessageAttributeValue.builder()
                            .dataType("String")
                            .stringValue(entry.getValue())
                            .build());
                }
            }
            
            SendMessageRequest request = SendMessageRequest.builder()
                    .queueUrl(queueUrl)
                    .messageBody(messageBodyJson)
                    .messageAttributes(sqsAttributes)
                    .build();
            
            SendMessageResponse response = sqsClient.sendMessage(request);
            LOG.info("Message sent to SQS queue: {} with MessageId: {}", queueUrl, response.messageId());
            return response.messageId();
            
        } catch (Exception e) {
            LOG.error("Error sending message to SQS queue: {}", queueUrl, e);
            throw new RuntimeException("Failed to send message to SQS", e);
        }
    }

    public void close() {
        if (sqsClient != null) {
            sqsClient.close();
        }
    }
}
