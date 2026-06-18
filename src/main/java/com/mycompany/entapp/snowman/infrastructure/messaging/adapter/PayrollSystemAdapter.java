/*
 * |-------------------------------------------------
 * | Copyright © 2018 Colin But. All rights reserved.
 * |-------------------------------------------------
 */
package com.mycompany.entapp.snowman.infrastructure.messaging.adapter;

import com.mycompany.entapp.snowman.infrastructure.aws.SqsClientWrapper;
import com.mycompany.entapp.snowman.infrastructure.messaging.PayrollSystemPort;
import com.mycompany.entapp.snowman.infrastructure.messaging.dto.EmployeeDTO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;

/**
 * Adapter for sending employee information to Payroll System via AWS SQS
 * Migrated from JMS to cloud-native AWS SQS messaging
 */
@Component
public class PayrollSystemAdapter implements PayrollSystemPort {

    private static final Logger LOGGER = LoggerFactory.getLogger(PayrollSystemAdapter.class);

    private SqsClientWrapper sqsClient;
    private String queueUrl;

    public PayrollSystemAdapter() {
        // Initialize AWS SQS client
        String awsRegion = System.getenv("AWS_REGION");
        if (awsRegion == null) {
            awsRegion = System.getProperty("aws.region", "us-east-1");
        }
        
        this.sqsClient = new SqsClientWrapper(awsRegion);
        
        // Get queue URL from environment variable
        this.queueUrl = System.getenv("AWS_SQS_PAYROLL_QUEUE_URL");
        if (this.queueUrl == null) {
            this.queueUrl = System.getProperty("aws.sqs.payroll.queue.url", "");
        }
        
        if (this.queueUrl.isEmpty()) {
            LOGGER.warn("AWS_SQS_PAYROLL_QUEUE_URL not configured. Payroll messages will not be sent.");
        }
    }

    @Override
    public void sendEmployeeInfo(final EmployeeDTO employeeDTO) {
        if (queueUrl.isEmpty()) {
            LOGGER.error("Cannot send employee info - SQS queue URL not configured");
            return;
        }
        
        try {
            LOGGER.info("Sending Employee Info {} to external Payroll system via SQS", employeeDTO);

            // Create message attributes to replace JMS properties
            Map<String, String> messageAttributes = new HashMap<>();
            messageAttributes.put("CorrelationId", "EmployeeId-" + employeeDTO.getId());
            messageAttributes.put("MessageId", "123-0000-" + employeeDTO.getId());
            messageAttributes.put("Priority", "1");
            messageAttributes.put("Pristine", "true");
            
            // Note: SQS doesn't have exact equivalents for JMS delivery modes and expiration
            // Consider using SQS message retention settings and visibility timeout instead
            // For non-persistent delivery, we can use standard SQS queue (not FIFO)
            
            // Send message to SQS
            String messageId = sqsClient.sendMessageWithAttributes(queueUrl, employeeDTO, messageAttributes);
            
            LOGGER.info("Employee info sent successfully. MessageId: {}, CorrelationId: {}", 
                       messageId, messageAttributes.get("CorrelationId"));
            
        } catch (Exception e) {
            LOGGER.error("Failed to send employee info to Payroll System", e);
            // In the original code, failures were acceptable (non-persistent delivery)
            // Consider implementing appropriate error handling based on business requirements
            LOGGER.warn("Employee payroll message lost - manual processing may be required for employee: {}", 
                       employeeDTO.getId());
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
