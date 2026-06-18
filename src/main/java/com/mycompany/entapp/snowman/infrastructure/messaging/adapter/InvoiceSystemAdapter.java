/*
 * |-------------------------------------------------
 * | Copyright © 2018 Colin But. All rights reserved.
 * |-------------------------------------------------
 */
package com.mycompany.entapp.snowman.infrastructure.messaging.adapter;

import com.mycompany.entapp.snowman.infrastructure.aws.SqsClientWrapper;
import com.mycompany.entapp.snowman.infrastructure.messaging.InvoiceSystemPort;
import com.mycompany.entapp.snowman.infrastructure.messaging.dto.ClientDTO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Adapter for sending client information to Invoice System via AWS SQS
 * Migrated from JMS to cloud-native AWS SQS messaging
 */
@Component
public class InvoiceSystemAdapter implements InvoiceSystemPort {

    private static final Logger LOGGER = LoggerFactory.getLogger(InvoiceSystemAdapter.class);

    private SqsClientWrapper sqsClient;
    private String queueUrl;

    public InvoiceSystemAdapter() {
        // Initialize AWS SQS client
        String awsRegion = System.getenv("AWS_REGION");
        if (awsRegion == null) {
            awsRegion = System.getProperty("aws.region", "us-east-1");
        }
        
        this.sqsClient = new SqsClientWrapper(awsRegion);
        
        // Get queue URL from environment variable
        this.queueUrl = System.getenv("AWS_SQS_INVOICE_QUEUE_URL");
        if (this.queueUrl == null) {
            this.queueUrl = System.getProperty("aws.sqs.invoice.queue.url", "");
        }
        
        if (this.queueUrl.isEmpty()) {
            LOGGER.warn("AWS_SQS_INVOICE_QUEUE_URL not configured. Invoice messages will not be sent.");
        }
    }

    @Override
    public void sendProjectInfo(final ClientDTO clientDTO) {
        if (queueUrl.isEmpty()) {
            LOGGER.error("Cannot send client info - SQS queue URL not configured");
            return;
        }
        
        try {
            LOGGER.info("Sending client info to Invoice System via SQS: {}", clientDTO);
            
            // Create correlation ID for message tracking
            String correlationId = "ClientID-" + clientDTO.getClientId();
            
            // Send message to SQS
            String messageId = sqsClient.sendMessage(queueUrl, clientDTO, correlationId);
            
            LOGGER.info("Client info sent successfully. MessageId: {}, CorrelationId: {}", 
                       messageId, correlationId);
            
        } catch (Exception e) {
            LOGGER.error("Failed to send client info to Invoice System", e);
            // Consider implementing retry logic or dead letter queue handling
            throw new RuntimeException("Failed to send message to Invoice System", e);
        }
    }

    /**
     * Cleanup method to close SQS client
     */
    public void destroy() {
        if (sqsClient != null) {
            sqsClient.close();
        }
    }
}
