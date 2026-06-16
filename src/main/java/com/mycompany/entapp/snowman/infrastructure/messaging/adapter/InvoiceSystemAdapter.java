/*
 * |-------------------------------------------------
 * | Copyright © 2018 Colin But. All rights reserved.
 * | Modified for AWS cloud compatibility - Migrated from JMS to Amazon SQS
 * |-------------------------------------------------
 */
package com.mycompany.entapp.snowman.infrastructure.messaging.adapter;

import com.mycompany.entapp.snowman.infrastructure.messaging.InvoiceSystemPort;
import com.mycompany.entapp.snowman.infrastructure.messaging.dto.ClientDTO;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.MessageAttributeValue;
import software.amazon.awssdk.services.sqs.model.SendMessageRequest;
import software.amazon.awssdk.services.sqs.model.SendMessageResponse;

import javax.annotation.PostConstruct;
import javax.annotation.PreDestroy;
import java.util.HashMap;
import java.util.Map;

@Component
public class InvoiceSystemAdapter implements InvoiceSystemPort {

    private static final Logger LOGGER = LoggerFactory.getLogger(InvoiceSystemAdapter.class);

    private SqsClient sqsClient;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Value("${aws.sqs.invoice.queue.url:#{environment.INVOICE_QUEUE_URL}}")
    private String invoiceQueueUrl;

    @Value("${aws.region:#{environment.AWS_REGION ?: 'us-east-1'}}")
    private String awsRegion;

    @PostConstruct
    public void init() {
        // Initialize AWS SQS client
        sqsClient = SqsClient.builder()
            .region(software.amazon.awssdk.regions.Region.of(awsRegion))
            .build();
        LOGGER.info("AWS SQS client initialized for Invoice System with queue: {}", invoiceQueueUrl);
    }

    @PreDestroy
    public void cleanup() {
        if (sqsClient != null) {
            sqsClient.close();
            LOGGER.info("AWS SQS client closed");
        }
    }

    @Override
    public void sendProjectInfo(final ClientDTO clientDTO) {
        LOGGER.info("Sending client info to Invoice System via SQS: {}", clientDTO);
        
        try {
            // Serialize ClientDTO to JSON
            String messageBody = objectMapper.writeValueAsString(clientDTO);

            // Create message attributes for correlation (similar to JMS correlation ID)
            Map<String, MessageAttributeValue> messageAttributes = new HashMap<>();
            messageAttributes.put("CorrelationId", MessageAttributeValue.builder()
                .dataType("String")
                .stringValue("ClientID-" + clientDTO.getClientId())
                .build());
            messageAttributes.put("MessageType", MessageAttributeValue.builder()
                .dataType("String")
                .stringValue("ClientInfo")
                .build());

            // Send message to SQS
            SendMessageRequest sendMessageRequest = SendMessageRequest.builder()
                .queueUrl(invoiceQueueUrl)
                .messageBody(messageBody)
                .messageAttributes(messageAttributes)
                .build();

            SendMessageResponse response = sqsClient.sendMessage(sendMessageRequest);
            
            LOGGER.info("Successfully sent client info to Invoice System. MessageId: {}, ClientId: {}", 
                response.messageId(), clientDTO.getClientId());

        } catch (Exception e) {
            LOGGER.error("Failed to send client info to Invoice System via SQS: {}", e.getMessage(), e);
            throw new RuntimeException("Failed to send message to Invoice System", e);
        }
    }
}
